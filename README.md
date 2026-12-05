# Taskflow

A lightweight, offline-first activity manager for Android, built with Kotlin and Jetpack Compose.

## Features

- **One main screen** listing pending activities in compact rows: title, due date, categories, reminder and repeat markers. Overdue activities are highlighted in red. One tap on the circle completes an activity (with undo); swipe left to delete (with undo); tap a row to edit.
- **Grouping toggle**: by date (Overdue, Today, Tomorrow, Upcoming, Later, No date) or by category. An activity with several categories appears under each of them.
- **Filters**: any combination of categories, a due-date range (presets or a custom range), and status (Pending, Completed, All). Active filters show as removable tags, with Clear all.
- **Quick add / edit sheet**: title (required), optional description, due date with Today/Tomorrow shortcuts, optional time, reminder (date and time), repeat (None, Daily, Weekly, Monthly, Yearly, Custom every N days/weeks/months/years), multiple categories, and Pending/Completed status.
- **Repeating activities**: completing one schedules the next occurrence, carrying its categories and reminder forward.
- **Categories**: create, rename, recolour and delete. Deleting a category keeps its activities.
- **Reminders**: one exact alarm per reminder, re-created after reboot, app updates and time changes, with Complete and Snooze actions in the notification. No other background work.
- **Settings**: light, dark or system theme and 24-hour time.

## Upgrading from 1.0

Installing 2.0 over 1.0 keeps every task, category and reminder (Room migration 1 to 2). Each task's category becomes a category link, subtasks become standalone activities, archived tasks return to the list, In progress and On hold become Pending, and Cancelled becomes Completed. Attachments, activity history and saved views are removed with the features that used them. The migration is covered by an instrumented test built from 1.0's exact schema, and CI installs the real 1.0.0 APK, upgrades it to the new build and checks the data.

## Architecture

```
app/src/main/java/com/taskflow/app
├── TaskflowApp.kt          Application + AppContainer (manual DI)
├── MainActivity.kt         Single activity, edge-to-edge Compose host
├── domain/                 Models, filtering, grouping and recurrence rules (unit tested), date helpers
├── data/db/                Room entities, DAOs, database and migration
├── data/repo/              TaskRepository (single write path), SettingsRepository (DataStore), first-run sample data
├── notifications/          AlarmManager scheduler and receivers (reminder, actions, boot)
└── ui/
    ├── theme/              Colour schemes, typography, shapes
    ├── components/         Small shared pieces and pickers
    ├── state/              MainViewModel
    ├── navigation/         Three-destination NavHost
    └── screens/            main (list, editor sheet, filter sheet), categories, settings
```

## Build

Requires JDK 17 and the Android SDK (API 35).

```
./gradlew assembleRelease     # minified, signed APK in app/build/outputs/apk/release
./gradlew testDebugUnitTest   # unit tests
```

GitHub Actions builds both APKs on every push to `taskflow-android`. Release builds are signed with `app/debug.keystore` unless `TASKFLOW_KEYSTORE` and `TASKFLOW_KEYSTORE_PASSWORD` are set. Use your own private upload key before publishing to Google Play.
