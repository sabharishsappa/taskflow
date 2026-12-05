# Taskflow

A premium, offline-first personal task manager for Android, built with Kotlin and Jetpack Compose.

## Features

- **Tasks** with title, notes, category, due date and optional time, priority (Low, Medium, High, Urgent), status (Not started, In progress, On hold, Completed, Cancelled), multiple reminders, attachments, created and modified dates, and a full activity history.
- **Subtasks** at any depth, each with its own status, due date and reminders. Progress (for example 4/7) is calculated automatically, subtasks can be reordered by drag, and the parent's status follows its subtasks.
- **Actions**: one-tap complete (with undo), swipe to complete or delete, edit, duplicate (deep copy), archive, delete (with undo), and quick reschedule.
- **Dashboard** with summary cards (active, done today, pending, overdue, overall completion), focus lists (today's timeline, upcoming, overdue, in progress, high priority, completed), upcoming deadlines, weekly completion chart and category distribution.
- **Views**: list (expandable cards), Kanban board with drag-and-drop between statuses, timeline, and month or week calendar.
- **Search, filters and sorting** shared by every view: text search over title and notes; filters for date range, category, priority, status, pending or completed, overdue, today, upcoming or undated, has reminders and has subtasks; sorting by due date, priority, creation date, last update or title, ascending or descending; saved filter combinations as custom views.
- **Categories** with custom colours and icons, per-category summaries, and the 8 default categories.
- **Reminders and notifications**: exact alarms that survive Doze, reboot, app updates and time-zone changes; due-time alerts; a daily summary of overdue, today and tomorrow; Complete and Snooze actions right in the notification.
- **Settings**: light, dark or system theme; default view and sorting; week start; date and time format; default reminder and snooze length; notification controls; JSON backup and restore; CSV export (opens in Excel); archive; sample data.

## Architecture

```
app/src/main/java/com/taskflow/app
├── TaskflowApp.kt          Application + AppContainer (manual DI)
├── MainActivity.kt         Single activity, edge-to-edge Compose host
├── domain/                 Pure Kotlin models, filter/sort engine (unit tested), date helpers
├── data/db/                Room entities, DAOs, database
├── data/repo/              TaskRepository (all writes, activity log, subtask sync), SettingsRepository (DataStore), sample data
├── notifications/          AlarmManager scheduler, receivers (reminder, actions, boot), daily summary worker
├── backup/                 JSON backup/restore and CSV export through the Storage Access Framework
└── ui/
    ├── theme/              Design tokens: colour schemes, typography, shapes, spacing
    ├── components/         Cards, pills, progress, charts, pickers, reorderable list
    ├── state/              MainViewModel (shared filter/sort/view state, dashboard)
    ├── navigation/         Bottom navigation + NavHost
    └── screens/            home, tasks (list/board/timeline/filters), calendar, categories, settings, editor, detail
```

- **MVVM + unidirectional data flow.** Room exposes `Flow`s; the repository combines them into `TaskItem`s; ViewModels expose `StateFlow`s; Compose renders state.
- **One filter engine** (`domain/TaskQuery`) powers list, board, timeline and calendar, so filters behave identically everywhere.
- **Database**: `categories`, `tasks` (self-referencing `parentId` for unlimited subtask depth, cascade delete), `reminders`, `attachments`, `activity`, `saved_views`. The schema is exported to `app/schemas` for future migrations.
- **Ready to scale**: the repository is the single write path, so cloud sync, recurring tasks, sharing or analytics can be layered on without touching the UI.

## Build

Requires JDK 17 and the Android SDK (API 35).

```
./gradlew assembleRelease     # minified, signed APK in app/build/outputs/apk/release
./gradlew testDebugUnitTest   # unit tests
```

GitHub Actions builds both APKs on every push to `taskflow-android`. Release builds are signed with `app/debug.keystore` unless `TASKFLOW_KEYSTORE` and `TASKFLOW_KEYSTORE_PASSWORD` are set. Use your own private upload key before publishing to Google Play.
