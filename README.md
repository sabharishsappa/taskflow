# Taskflow

A premium, offline-first task manager for Android, built with Kotlin and Jetpack Compose. No account, no internet, no ads, no tracking: everything stays on the device.

## Features

- **Tasks**: title (required), notes, due date and optional time, reminder, priority (Low, Medium, High, Urgent), status (Pending, In progress, Completed), important star, multiple categories, subtasks, repeat rules, created/modified/completed dates. Create, edit, duplicate, complete, skip, reschedule, archive and delete (with undo).
- **Views**: All, Today, Upcoming, Overdue, Important and Completed (with completion dates), plus Archive and per-category lists. Group by date, category or none; sort by due date, priority, created or title.
- **Search and filters**: global search over titles, notes and subtasks. Filters for several categories, date range, priority, status, repeating or one-time, and overdue/upcoming/completed, all combinable, shown as removable tags with Clear all. Save any combination as a named view.
- **Repeating tasks**: daily, weekly, monthly, yearly or custom (every N days/weeks/months/years), specific weekdays, a day of the month, an end date or a number of occurrences. Completing or skipping an occurrence creates the next one; history is kept; edits apply to one occurrence or the whole series; duplicates are impossible by design.
- **Reminders**: exact alarms that survive reboots and updates. Notifications offer Complete, Snooze (10 min, 30 min, 1 hour, tomorrow or a custom time) and Delete (with confirmation and a this-occurrence/whole-series choice); tapping opens the task.
- **Calendar**: month grid with category-coloured dots, configurable first day of week, day list and add-on-date.
- **Categories**: eight defaults (Personal, Work, Finance, Family, Health, Shopping, Learning, Others), each with one consistent colour and icon everywhere; create, edit and delete your own.
- **Backup and restore**: manual backups to any folder, scheduled daily/weekly/monthly backups to app storage or a chosen folder (last 10 kept), SHA-256 verification, restore on any device by merging or replacing (replace always asks for confirmation).
- **Excel**: export all tasks (including completed and archived) to .xlsx with IDs, repeat rules and subtasks; import with a preview that validates every row, detects existing tasks by ID (add new, update or skip) and creates real, working tasks and series; downloadable sample template with an Instructions sheet.
- **Design**: light, dark or system theme; compact inset-grouped lists, subtle animations, haptic completion; bottom navigation (Tasks, Calendar, Categories, Settings) with a prominent add button.

## Upgrading

Installing 3.0 over 1.0 or 2.0 keeps every task, category and reminder (Room migrations 1 to 2 to 3). Repeating tasks from 2.0 become series and continue on schedule. Instrumented tests build version 1 and version 2 databases and upgrade them, and CI installs the real 1.0.0 APK, upgrades it to the new build and checks the data.

See [ARCHITECTURE.md](ARCHITECTURE.md) for the design: schema, recurrence engine, notification plan, backup and Excel formats, and sync readiness.

## Build

Requires JDK 17 and the Android SDK (API 35).

```
./gradlew assembleRelease     # minified, signed APK in app/build/outputs/apk/release
./gradlew testDebugUnitTest   # unit tests
```

GitHub Actions builds both APKs on every push to `taskflow-android`. Release builds are signed with `app/debug.keystore` unless `TASKFLOW_KEYSTORE` and `TASKFLOW_KEYSTORE_PASSWORD` are set. Use your own private upload key before publishing to Google Play.
