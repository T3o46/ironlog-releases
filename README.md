# IronLog — Native Android Workout Tracker (Hevy-Inspired)

**IronLog** is an offline-first native Android workout tracking app built with **Kotlin, Jetpack Compose, Material 3, Room, and DataStore**.

## Features

- **Live Workout Logger**:
  - Real-time workout timer, live volume, and completed sets counter.
  - Minimizable live workout bar so you can browse exercises or past history mid-session.
  - Shows **Previous** session performance inline beside every set (tap to auto-fill).
  - Set types: **Normal**, **Warm-up (`W`)**, **Drop Set (`D`)**, and **Failure (`F`)**, plus optional **RPE**.
  - **Auto Rest Timer** on set completion with `-15s`, `+15s`, `Skip`, custom per-exercise rest durations, vibration, and sound alert.
  - Automatic **Personal Record (PR)** detection (heaviest weight & estimated 1RM via Epley formula) with celebratory summary dialog.
- **Routine Builder & Templates**:
  - 5 pre-loaded routines ready out of the box (**Push Day PPL**, **Pull Day PPL**, **Leg Day PPL**, **Upper Body Strength**, **Full Body Foundations**).
  - Create, edit, reorder, duplicate, and delete routines, or save any finished workout as a new routine.
- **Exercise Library (66+ Built-In + Custom)**:
  - Search and filter by muscle group and equipment.
  - Dedicated **Exercise Detail** view with **About**, **History**, and **Charts** (Estimated 1RM, Max Weight, Session Volume).
  - Create and manage unlimited custom exercises.
- **Analytics & Body Measurements**:
  - Weekly volume trend chart, workouts-per-week bar chart, 30-day muscle group set distribution, and Personal Records leaderboard.
  - Body log for weight, body fat %, chest, waist, arms, and thighs with bodyweight trend chart.
- **Calendar History, Streaks & Offline Backup**:
  - Interactive monthly workout calendar (tap any highlighted day to view workouts).
  - Weekly goal progress bar and consecutive weekly streak tracking.
  - Toggle **kg / lbs**, **Dark / Light / System** theme, rest timer defaults, and alerts.
  - **Export / Restore Full Backup (JSON)** and **Export Workouts (CSV)** via Android Storage Access Framework.

## How to Run on Your Android Phone

1. Install **[Android Studio](https://developer.android.com/studio)** (Ladybug or newer) if you don't already have it.
2. Open this project folder (`IronLog`) in Android Studio and let Gradle sync automatically.
3. On your Android phone, enable **Developer Options** and **USB Debugging** (or **Wireless Debugging** on Android 11+).
4. Connect your phone to your PC (or pair wirelessly in Android Studio's Device Manager), select your phone from the target device dropdown, and click **Run ▶**.
5. To build an installable APK directly: go to **Build → Build Bundle(s) / APK(s) → Build APK(s)** in Android Studio.

## Tech Stack

- **UI**: Jetpack Compose + Material 3 + custom Compose Canvas charts
- **Architecture**: Single-Activity MVVM (`StateFlow` + `AndroidViewModel`)
- **Database**: Room (`SQLite` with relational entities, cascading foreign keys, and transactions)
- **Preferences**: Jetpack DataStore Preferences
- **Backup/Export**: Gson (JSON) + RFC-4180 CSV exporter
- **Min SDK**: Android 8.0 (API 26) | **Target/Compile SDK**: Android 15 (API 35)
