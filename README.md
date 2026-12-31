# Stride 2027 — New Year Resolution & Gamified Task Tracker (Android)

Built natively in Kotlin with Material 3 for **Samsung S22 Ultra** (Android 8.0+ / API 26–35).

## Features
- **Custom Resolutions & To-Do List**: Create tasks with start dates (e.g. *Go to gym* starting Jan 1), categories, notes, repeat days, and custom reward points.
- **Exact Daily Reminder Alarms**: Uses `AlarmManager.setExactAndAllowWhileIdle` and `BOOT_COMPLETED` receiver so reminders survive restarts. Choose between standard reminders or urgent alarm-sound alerts.
- **Interactive Notification Shade Actions**: Mark tasks **Done (+X pts)** or **Snooze 10m** directly from the notification shade without opening the app.
- **Gamified Monthly Goal**: Track daily streaks, points earned today, monthly target progress bar, and a daily completion log.
- **Interactive Home Screen Widget**: Check off tasks and view your monthly goal directly from your S22 Ultra home screen.
- **Adaptive UI (All Themes)**: Full Material 3 Light, Dark, and Auto (Samsung One UI) theme support.

## Project Structure (Modular & Easy to Customize)
- `app/src/main/java/com/stride/resolutiontracker/data/` — Models, SQLite database, preferences
- `app/src/main/java/com/stride/resolutiontracker/alarm/` — Exact alarm scheduling & snooze logic
- `app/src/main/java/com/stride/resolutiontracker/notification/` — Channels & interactive Done/Snooze notifications
- `app/src/main/java/com/stride/resolutiontracker/receiver/` — Alarm trigger, notification actions, reboot recovery
- `app/src/main/java/com/stride/resolutiontracker/widget/` — Interactive Home Screen AppWidget
- `app/src/main/java/com/stride/resolutiontracker/ui/` — RecyclerView adapters

## Build & Install (VS Code)
1. Open this folder in VS Code.
2. Run **Terminal → Run Build Task** (`Ctrl+Shift+B`) to build `app/build/outputs/apk/debug/app-debug.apk`.
3. Enable **USB debugging** on your S22 Ultra and run the VS Code task **"Install APK to Connected Android Device"** (or copy the `.apk` and install it directly).

## Samsung S22 Ultra Tip
After installing, open **Settings** inside Stride 2027 and tap:
1. **Allow** for Notifications
2. **Manage** for Exact Alarm Timing
3. **Samsung S22 Battery: Set Unrestricted** so One UI never delays your 6:00 AM alarm.
