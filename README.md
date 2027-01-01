## 📝 Changelog

### v2.9.3
- 🔤 **Character Encoding Fix**: Repaired double-encoded UTF-8 mojibake across all 11 languages (`strings.xml`), fixing corrupted bullets, dashes, checkmarks, non-Latin characters, and stray euro symbols — including the **About** subtitle. Stripped stray BOMs and validated clean UTF-8 XML.
- 🎚️ **Dedicated World Clock Slider Page**: Added a modern, full-screen Time Slider page opened from a button inside the **World Clock** tab (no extra floating island icon). Keep the `-12h` to `+12h` slider and Home readout pinned at the top — or tap the **Date & Time** picker (or the Home time/date) to jump to any custom date and time — while previewing time, date, day changes (`+1d`/`-1d`, Yesterday/Tomorrow), and Day/Night indicators across all selected countries simultaneously.
- 🧩 **Modern, Adaptive Clock Widgets**:
  - Added dynamic `onAppWidgetOptionsChanged` text & padding scaling so fonts and spacing resize smoothly across **Compact**, **Medium**, and **Large** dimensions.
  - Renamed **"World Clock: Home"** to **"Clock: Home"** across all 11 languages.
  - Upgraded **World Clock: Dual** to automatically switch between side-by-side and stacked vertical layouts based on widget size.
  - Added 3 new modern clock widgets: **Clock: Minimal**, **Clock: Stacked**, and **World Clock: Trio** (Home + up to 2 selected cities).
  - Updated the Next Alarm widget with responsive typography scaling.
- 📝 **README Changelog**: Moved the Changelog to the very beginning of `README.md` before all other sections.

### v2.9.2
- 🛡️ **Wake-Up Assurance Mode**: Optional per-alarm feature (disabled by default) requiring a wake-up task after the final snooze before the alarm is considered complete.
- 💤 **Configurable Snoozes & Session Cap**: Set maximum snoozes (`0–10`) and snooze intervals per alarm; snoozes stay strictly inside the original alarm session rather than creating duplicate alarms.
- 📷 **QR Code Scan Challenge (Recommended • Strongest)**: Fully offline CameraX + ZXing QR scanner allowing users to register a QR code placed in another room so they must physically get up to scan it.
- 🧮 **Math & Steps Challenges**: Configurable arithmetic problems (`Easy`/`Medium`/`Hard`, `1–5` questions) with a built-in numeric keypad, or walking steps using the hardware step detector with a low-battery accelerometer fallback.
- 🔀 **Independent Concurrent Alarm Sessions**: Overlapping alarms ring and persist independently in Room (`wake_up_sessions`, `MIGRATION_7_8`) and resume reliably across device restarts without interfering with each other.
- 🌐 **Full 11-Language Parity**: Synced all 418 string keys across English, Arabic, German, Spanish, French, Hindi, Japanese, Portuguese, Russian, Turkish, and Chinese.

### v2.9.1
- 🎚️ **World Clock Time Converter Slider**: Added a Samsung Clock–style `-12h` to `+12h` slider (15-minute increments) to preview shifted times, dates, relative days, and time differences across Home and all selected countries simultaneously.
- 🔄 **Preview Mode & Quick Reset**: Displays a clear `PREVIEW` offset badge while scrubbing and provides a one-tap **Reset to Now** button to return to live ticking time.

### v2.9
- 🌍 **World Clock Tab in Island**: Added a dedicated **World Clock** tab to the floating island to view your home country and selected countries' live times offline, complete with a searchable city/country catalog, time differences, and day indicators.
- ⚙️ **Streamlined Settings Placement**: Moved **Settings** out of the floating island to the top bar across every tab so navigation remains clean and spacious.
- 🧩 **Three World Clock Home Screen Widgets**: Choose from **Home Country only**, **Selected Country only**, or **Both Home & Selected** live home screen widgets powered by battery-free `TextClock`.
- ➕ **Fixed Add Alarm Button**: Pinned the **Add Alarm** button at the top of the Alarms tab so it stays accessible while scrolling.
- ♾️ **Unlimited Timers & Stopwatches**: Removed the 5-timer cap and added support for creating unlimited named stopwatches with independent lap tables.
- 🧈 **Smooth Scrolling Fix**: Eliminated bottom-of-list jerking and upward repositioning by rendering the floating island as an overlay with stable scroll content padding.

### v2.8
- 📁 **Alarm Group Isolation**: Alarms added to a group now appear only inside that group, keeping the main alarm list clean and clutter-free.
- 🗑️ **Deleted Alarm History**: History entries belonging to deleted alarms are clearly marked with a `DELETED` badge and *"Alarm no longer exists"* subtitle.
- 🔔 **Upcoming Alarm Controls**:
  - Configurable pre-alarm reminder notifications (default: 30 min before) directly in the Add/Edit Alarm dialog.
  - Notification action button to skip that occurrence only without changing the recurrence schedule.
  - Samsung Clock–style prompt when manually turning off a recurring alarm to skip just the next occurrence and automatically re-enable afterward.
- ℹ️ **Dynamic About Version**: Fixed the About subtitle across all 11 languages to dynamically display the actual installed app version.
- 🔄 **In-App Updater Reliability**: Added HTTP redirect handling, highest-version fallback, and direct HTTP streaming download fallback when `DownloadManager` is unavailable.
- 📎 **Feedback Attachments**: Attach images and videos when submitting bug reports, feedback, or feature requests, and share them directly via email or other apps.

### v2.7
- ⏭️ **Skip Upcoming Occurrences**: Skip the next 1, 2, 3, or any number of consecutive upcoming occurrences for Daily, Cyclic (every X days), Weekly (every X weeks), Monthly, and Yearly alarms without modifying the original recurrence interval or start date. Preview exact dates before confirming, restore skipped dates, or clear all skips.
- 🔄 **Improved Update Experience**: Displays currently installed version, latest available version, download source (`F-Droid`), live download progress bar (`%` and `MB / MB`), and validates downloaded APKs before installation.
- ⚡ **Seamless Permission Resume**: Automatically resumes APK installation upon returning from Android's *Install unknown apps* settings—no app restart required.
- 📝 **Dynamic Version & Release Notes**: **What's New** and **Settings → About** now read the installed version dynamically from `PackageManager` and stay synchronized with the latest changelog.
- 🛡️ **DST & Recurrence Hardening**: Added DST safety margin for cyclic day calculations and last-weekday-of-month (`ordinal = -1`) support for monthly/yearly alarms.

### v2.6
- 📁 **Alarm Groups & Details Page**: Create, rename, delete, and toggle entire alarm groups with dedicated group details pages.
- ☑️ **Bulk Alarm Management**: Long-press alarms inside a group to multi-select for bulk sound, vibration, ringtone, enable/disable, move, remove from group, or delete actions.
- 🔔 **Reminder Notifications**: Configurable pre-alarm reminder alerts (default 30 min before) for alarms and groups.
- 📤 **JSON Export & Import**: Export selected alarms and import them later with a duplicate-alarm warning gate.
- ↩️ **Global Back Navigation**: Consistent system back button and edge-swipe support across all nested screens.

### v2.4
- 🐛 **GitHub Bug & Feedback Reporter**: Replaced the Outlook email link in Settings with a built-in **Report a Bug / Feedback** dialog that pre-fills GitHub issues with mandatory diagnostic device info and a one-click **Copy Report** button.
- ⭐ **Star on GitHub**: Added a **Star on GitHub** option in Settings to easily support the repository.
- ↔️ **Directional Tab Transitions**: Added smooth horizontal slide animations when switching between Alarms, Timers, Stopwatch, and Settings.
- 🏝️ **Scroll-Aware Navigation Island**: Bottom navigation island now stays hidden while scrolling down and reappears when scrolling up.

### v2.3
- 🔄 **F-Droid Update Checker**: Added **Settings → Updates** with manual **Check for Updates**, optional check-on-launch, and optional auto-download + install prompt from F-Droid.
- 🎨 **Card & Navigation Polish**: Distinct card backgrounds per recurrence type with matching contrasting sound chips, tap-to-edit alarm cards, stronger bottom scroll blur, and auto-hiding floating island navigation bar.

### v2.1
- ✨ **What's New Screen**: Displays release highlights immediately after first install or update, before requesting system permissions.
- 🔁 **Every N Weeks / Months / Years Recurrence**: Full interval recurrence support for Weekly, Monthly, and Yearly alarms (in addition to Every N Days).
- ⚙️ **Logically Grouped Settings**: Settings organized by General, Appearance, Timers & Alerts, Permissions, and About at the bottom.
- 📦 **F-Droid Note**: Added clarity on F-Droid signing and publishing delays.

### v2.0
- 🏝️ **Floating Island Navigation**: Replaced the full-width bottom bar with a centered, icon-only floating pill island.
- 🌫️ **Intuitive Scroll Soft-Blur**: Added a smooth bottom fade overlay whenever more content is available below to scroll across Alarms, Timer, Stopwatch, Settings, About, History, and Dialogs.
- ✨ **Cleaner Interval Badge**: Simplified cyclic alarm labels from `CYCLIC · EVERY 3D` to `EVERY 3D` across all 11 languages.

### v1.8.4
- 🧩 **Home Screen Widget**: Displays your next scheduled alarm with quick shortcuts to Alarms, Timer, and Stopwatch.
- 🎛️ **Quick Settings Notification Tiles**: Added Android Quick Settings tiles for **Next Alarm**, **Timer**, and **Stopwatch**.
- ✏️ **Rename Timers & Compact View**: Tap any timer title to give it a custom name, and toggle a space-saving compact view for timers.
- 🔔 **Auto-Open Control & Heads-Up Notification**: Added a Settings toggle for auto-opening the app when a timer finishes; when off, rings with a clickable heads-up push notification banner and Stop button.
- 🔕 **Clean Notification & Audio Fix**: Eliminated system notification chimes on ringing timers and removed lingering non-running notifications after pause/dismiss.

### v1.8.3
- ⏰ **Duplicate Time Conflict Check**: Real-time collision detection for identical times on the same date with confirmation prompts.
- 📐 **Screen Space Optimization**: Removed top app name header and streamlined Next Alarm indicator into an ultra-compact chip.
- 📑 **View Mode Switcher**: Added user-selectable Cards and List (~58dp) views with persistent state.
- 🎨 **Unified Transparent Icon**: Completely transparent background and standardized safe-zone geometry across all launcher formats.

*(For full historical release notes, see the in-app About section or git tags).*

---

# Cyclic Alarms

[![Get it on F-Droid](https://img.shields.io/badge/Get%20it%20on-F--Droid-3DDC84?style=for-the-badge&logo=f-droid&logoColor=white)](https://f-droid.org/en/packages/com.beemasfincon.cyclicalarms/)

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android_7.0%2B_(API_24)-green.svg)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-purple.svg)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack_Compose_Material_3-4285F4.svg)](https://developer.android.com/jetpack/compose)
[![Architecture](https://img.shields.io/badge/Architecture-MVVM_%2B_Room-informational.svg)](#-architecture--tech-stack)
[![Privacy](https://img.shields.io/badge/Privacy-No_Ads_%7C_Zero_Telemetry-success.svg)](#-privacy--permissions)

> **Cyclic & shift alarms with groups, skip dates, timers, stopwatch & reminders.** A modern, robust, **100% ad-free** Android alarm clock built for irregular rosters, shift workers, rotating schedules, and custom cyclical routines that standard weekly alarm apps cannot handle.

> [!IMPORTANT]
> **F-Droid Exclusive:** Official signed releases of **Cyclic Alarms** are distributed **exclusively on [F-Droid](https://f-droid.org/en/packages/com.beemasfincon.cyclicalarms/)** — not on Google Play or third-party app stores.

---

<p align="center">
  <img src="screenshots/cyclic_alarms_v2_9_mockup.png" alt="Cyclic Alarms v2.9.1 UI & Tabs Overview" width="92%" />
</p>

---

## 📌 Table of Contents

- [Changelog](#-changelog)
- [Core Capabilities](#-core-capabilities)
- [Architecture & Tech Stack](#-architecture--tech-stack)
- [Project Structure](#-project-structure)
- [Engine Highlights](#-engine-highlights)
  - [1. Flexible Recurrence Engine](#1-flexible-recurrence-engine)
  - [2. Conflict & Collision Detection](#2-conflict--collision-detection)
  - [3. Lock Screen Over-Keyguard Ringing](#3-lock-screen-over-keyguard-ringing)
  - [4. Synthesized Audio Engine](#4-synthesized-audio-engine)
- [Privacy & Permissions](#-privacy--permissions)
- [Building & Development](#-building--development)
- [License & Contributions](#-license--contributions)

---

## ⚡ Core Capabilities

- 🔁 **Flexible Recurrence Patterns**:
  - **Once (One-off)**: Single execution; automatically disables upon ringing or dismissal without ghost alarms.
  - **Daily & Cyclic**: Recur daily or every $N$ days (e.g., every 3, 4, 14 days) anchored from a precise epoch date.
  - **Weekly**: Multi-day weekday masks (Mon–Sun combinations).
  - **Monthly**: Recur on fixed day of month (e.g., 20th), ordinal day of week (e.g., 3rd Tuesday), or multi-select dates grid.
  - **Yearly**: Recur annually on fixed calendar dates or ordinal weekday expressions.
- ⚠️ **Duplicate Time Collision Detection**: Proactive 365-day projection checks to identify overlapping alarms on matching dates with non-blocking confirmation dialogs.
- 📐 **Adaptive UI Density**: Seamless toggle between rich visual Cards and ultra-dense List view (~58dp) with SharedPreferences persistence.
- ⏱️ **Unlimited Multi-Timer & Multi-Stopwatch System**:
  - Create unlimited concurrent timers with individual progress tracking and custom labels.
  - Create unlimited named stopwatches with millisecond precision and independent lap delta analysis.
  - Background execution powered by persistent, non-dismissible Foreground Services.
- 🌍 **Offline World Clock & Widgets**:
  - Dedicated World Clock tab to view your home country and selected countries' live times offline with time differences and day offsets.
  - Three home screen widgets: Home country only, Selected country only, and Dual (Home & Selected).
- 🔔 **Snooze Engine & Dynamic Notifications**: Real-time ticking down countdown notifications with immediate action buttons.
- 🎨 **Display & Theming**:
  - True AMOLED pure black theme (`#000000`) for maximum power efficiency on OLED panels.
  - Light mode with customizable background luminosity slider.
  - 12-Hour / 24-Hour time format consistency across all views and alerts.
- 🌐 **100% Offline Multi-Language Support**: Complete native localization for 11 languages (English, Arabic, German, Spanish, French, Hindi, Japanese, Portuguese, Russian, Turkish, Chinese).

---

## 🛠 Architecture & Tech Stack

The application follows Google's recommended Android Architecture Guidelines with a reactive, unidirectional data flow (UDF) powered by Kotlin Coroutines & Jetpack Compose:

```mermaid
flowchart TD
    subgraph UI_Layer ["UI Layer (Jetpack Compose + Material 3)"]
        Dashboard["AlarmDashboard / ViewModels"]
        TimerUI["TimerScreen"]
        StopwatchUI["StopwatchScreen"]
    end

    subgraph State_Layer ["State Management & Domain Logic"]
        ViewModel["AlarmViewModel (StateFlow & SharedFlow)"]
        RecurrenceEngine["CyclicCalculationEngine"]
        ConflictEngine["AlarmConflictDetector"]
    end

    subgraph Data_Layer ["Data & Storage Layer (Room DB)"]
        RoomDB[("Room Database (SQLite)")]
        AlarmDao["AlarmDao / HistoryDao"]
        Prefs["Encrypted SharedPreferences"]
    end

    subgraph System_Layer ["Android System Services"]
        AlarmMgr["Android AlarmManager (Exact & RTC_WAKEUP)"]
        AudioService["AudioTrack (Synth) + MediaPlayer"]
        FgService["Foreground Notification Service"]
    end

    Dashboard --> ViewModel
    TimerUI --> ViewModel
    StopwatchUI --> ViewModel

    ViewModel --> RecurrenceEngine
    ViewModel --> ConflictEngine
    ViewModel --> AlarmDao

    AlarmDao --> RoomDB
    ViewModel --> Prefs

    ViewModel --> AlarmMgr
    AlarmMgr --> AudioService
    ViewModel --> FgService
```

### Technical Specifications

| Layer | Component / Library | Details |
|---|---|---|
| **Language** | Kotlin 2.0+ | Modern idiomatic Kotlin, Coroutines, Flow |
| **UI Framework** | Jetpack Compose + Material 3 | Declarative, pure Kotlin UI with edge-to-edge support |
| **Architecture** | MVVM / UDF | Clean separation of UI, Domain, and Local Data |
| **Database** | Room 2.6.x | SQLite abstraction, type converters, asynchronous DAOs |
| **Exact Scheduling** | `AlarmManager` | `setExactAndAllowWhileIdle()` via `RTC_WAKEUP` |
| **Audio Synthesis** | `AudioTrack` | Programmatic waveform synthesis (2400Hz/3200Hz tones) |
| **Background Ops** | Android Foreground Service | Ongoing persistent notifications for active timers/stopwatch |
| **Minimum SDK** | Android 7.0 (API 24) | Compatible through Android 15 (API 35) |

---

## 📂 Project Structure

```
Cyclic-Alarms/
├── app/
│   ├── build.gradle.kts                   # Dependency declarations & compile configs
│   └── src/main/
│       ├── AndroidManifest.xml             # System permissions & Service declarations
│       ├── java/com/example/
│       │   ├── data/
│       │   │   ├── Alarm.kt               # Core Entity model
│       │   │   ├── AlarmDao.kt            # Room database access interface
│       │   │   ├── AlarmDatabase.kt       # Room database instance & migrations
│       │   │   └── AlarmConflictDetector.kt# Duplicate time collision engine
│       │   ├── service/
│       │   │   ├── AlarmReceiver.kt       # BroadcastReceiver triggered by AlarmManager
│       │   │   ├── AlarmRingingService.kt # Foreground service handling alert & keyguard
│       │   │   └── TimerService.kt        # Persistent background timer/stopwatch service
│       │   ├── ui/
│       │   │   ├── AlarmDashboard.kt      # Main alarm list & responsive card layouts
│       │   │   ├── AlarmViewModel.kt      # Presentation state management
│       │   │   ├── RingingActivity.kt     # Full-screen lock-screen alert activity
│       │   │   ├── TimerScreen.kt         # Countdown timer UI & controls
│       │   │   ├── StopwatchScreen.kt     # Precision stopwatch & lap times
│       │   │   └── theme/                 # Dynamic light/dark/AMOLED palette
│       └── res/
│           ├── values/strings.xml         # Base strings
│           └── values-*/strings.xml       # 11 offline localized translations
├── fdroid/
│   └── com.beemasfincon.cyclicalarms.yml   # F-Droid build recipe metadata
├── fastlane/metadata/android/              # Play/F-Droid changelogs and release notes
└── README.md
```

---

## 🧠 Engine Highlights

### 1. Flexible Recurrence Engine
Unlike stock Android clocks that compute repeats on a 7-day bitmask, Cyclic Alarms evaluates calendar schedules through a mathematically rigorous projection:
- **Cyclic Calculation**: Computes $(TargetDate - AnchorDate) \pmod N == 0$, correctly accounting for leap years, daylight saving time (DST) shifts, and variable month lengths.
- **Ordinal Computations**: Dynamically computes patterns such as "the 3rd Tuesday" using `java.util.Calendar` day-of-week ordinal indices.

### 2. Conflict & Collision Detection
To prevent user confusion caused by accidental duplicate alarms:
- When a user adds or edits an alarm, `AlarmConflictDetector` simulates scheduled ring timestamps across all enabled alarms for a 365-day forward horizon.
- Collisions trigger an interactive warning dialog prompting the user to either review their settings or intentionally proceed with the overlap.

### 3. Lock Screen Over-Keyguard Ringing
Alarms must ring reliably without compromising device security:
- Implements `setShowWhenLocked(true)` and `setTurnScreenOn(true)` combined with `FLAG_KEEP_SCREEN_ON`.
- Displays strictly scoped ringing controls over the keyguard. Once snoozed or dismissed, the ringing activity finishes immediately, leaving the device locked without exposing the dashboard.

### 4. Synthesized Audio Engine
- Built-in alarm sounds (High Pitch, Zen Bowl, Cyber Alert, etc.) are generated mathematically via raw PCM byte streams fed into `AudioTrack`.
- No bloated static MP3/WAV assets are shipped in the APK, keeping the application payload under **~6 MB**.

---

## 🔒 Privacy & Permissions

This application is engineered under a zero-trust, privacy-first model:

| Permission | Purpose |
|---|---|
| `SCHEDULE_EXACT_ALARM` | Required on Android 12+ for exact-to-the-second alarm triggering |
| `USE_EXACT_ALARM` | Standard F-Droid / power clock permission for mission-critical alerts |
| `USE_FULL_SCREEN_INTENT` | Allows alarm ringing screen to wake and display over the keyguard |
| `POST_NOTIFICATIONS` | Displays snooze countdowns and persistent timer indicators |
| `WAKE_LOCK` | Keeps CPU awake momentarily while sound streams initialize |
| `FOREGROUND_SERVICE` | Manages ongoing background timers and stopwatches |

> **Privacy Note:** Cyclic Alarms contains zero ads, zero analytics, and zero tracking. `INTERNET` and `REQUEST_INSTALL_PACKAGES` are used strictly if you enable or trigger F-Droid update checks.

---

## 🔨 Building & Development

### Prerequisites
- **JDK**: OpenJDK 17 or 21
- **Android SDK**: Build Tools `34.0.0` or higher, Platform `android-35`
- **Gradle**: Wrapper configured (Gradle 9.x)

### Local Build Instructions

Clone the repository and build via Gradle:

```bash
# Clone the repository
git clone https://github.com/pramodbeema/cyclic-alarms.git
cd cyclic-alarms

# Build debug APK
./gradlew assembleDebug

# Run unit and lint checks
./gradlew test lint
```

The compiled APK will be located at:
```
app/build/outputs/apk/debug/app-debug.apk
```

---

## 📦 F-Droid Release Pipeline

<p align="left">
  <a href="https://f-droid.org/en/packages/com.beemasfincon.cyclicalarms/">
    <img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">
  </a>
</p>

Cyclic Alarms is built directly from source by the F-Droid build server using reproducible metadata:
- **Package ID**: `com.beemasfincon.cyclicalarms`
- **Recipe Location**: [`fdroid/com.beemasfincon.cyclicalarms.yml`](file:///fdroid/com.beemasfincon.cyclicalarms.yml)
- **Tag Standard**: Official releases use semantic tags prefixed with `v` (e.g., `v2.1`).
- **Version Code Standard**: 10-digit format (`YYYYMMDD##`) to guarantee strictly monotonically increasing integers across F-Droid infrastructure.

> **Note:** F-Droid updates may be delayed by a few days after a GitHub release due to F-Droid's automated build, verification, and signing process.

---

---

## 📄 License & Author

- **Author**: Pramod Beema ([bp.beema@outlook.com](mailto:bp.beema@outlook.com))
- **Organization**: Beema's FINCON
- **License**: [Apache License 2.0](LICENSE)
