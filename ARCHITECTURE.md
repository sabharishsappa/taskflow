# Taskflow 3.0 architecture

## Layers

```
app/src/main/java/com/taskflow/app
├── TaskflowApp.kt        Application + AppContainer (manual DI, nothing heavy at start-up)
├── MainActivity.kt       Single activity, splash until settings load, opens a task from a notification
├── domain/               Pure Kotlin: models, RecurrenceEngine, TaskLogic (views, search, filters, sort, grouping), dates
├── data/db/              Room entities, DAOs, AppDatabase with migrations 1→2→3
├── data/repo/            TaskRepository (the single write path), SettingsRepository (DataStore), sample data
├── notifications/        ReminderScheduler (AlarmManager), receivers, NotificationActionActivity (snooze/delete dialogs)
├── backup/               BackupManager (JSON + SHA-256), AutoBackupWorker (WorkManager)
├── excel/                XlsxWriter/XlsxReader (dependency-free OOXML), TaskSheet (columns, validation), ExcelManager
└── ui/                   Compose: navigation (bottom bar + detail routes), screens, components, theme
```

Every change goes through `TaskRepository`, which keeps timestamps, stable IDs, reminders and deletion records consistent. The UI observes one combined `Flow<List<TaskItem>>`; filtering, grouping and counting are pure functions in `TaskLogic`, so they are unit tested and cheap to recompute.

## Database (version 3)

| Table | Purpose |
|---|---|
| `tasks` | One row per task or per occurrence of a repeating task. `uuid` (unique), `createdAt`, `updatedAt`, `completedAt`, `status`, `priority`, `important`, `archived`, `dueDate` (epoch day), `dueTime` (minutes), `seriesId` + `occurrenceDate` (unique together), `snoozeAt`. |
| `subtasks` | Checklist items: `uuid`, `taskId` (cascade), `title`, `done`, `position`, timestamps. |
| `categories` | `uuid`, `name`, `color`, `icon`, `position`, timestamps. |
| `task_categories` | Many-to-many links. |
| `reminders` | Absolute reminder times per task. |
| `series` | Template and rule of a repeating task: title, notes, priority, time, reminder lead time, categories, subtask titles, frequency, interval, unit, weekday mask, day of month, start (anchor), end date, max count, generated count. |
| `tombstones` | `(entity, uuid, deletedAt)` for every deleted task, subtask, series and category. |

## Recurrence engine

`RecurrenceEngine.next(rule, anchor, after, generated)` returns the first date strictly after `after` that the rule produces from the series anchor, or null when the series has ended (end date or count). Dates are always computed from the anchor, not from the previous completion, so completing late, skipping or moving one occurrence never shifts the series. Weekly rules use the chosen weekdays (or the anchor's weekday) in blocks of N weeks; monthly rules clamp the 29th to 31st to short months.

When an occurrence is completed or skipped, `TaskRepository.generateNext` creates the next one (catching up past missed dates), copying the template's categories, subtasks and reminder lead time. It refuses to create an occurrence if one already exists for that date (also enforced by a unique index) or another pending occurrence exists, so double taps or a notification and the app acting at once can't create duplicates. Edits apply to "this occurrence" (task row only) or "all future" (task row and series template; a changed rule re-anchors the series).

## Notifications

One exact alarm per reminder (`setExactAndAllowWhileIdle` when allowed, inexact otherwise), plus one for a pending snooze stored in `tasks.snoozeAt` so it survives reboots. Alarms are rebuilt after boot, app update and time change. A notification carries Complete (broadcast, advances the series), Snooze (dialog: 10 min, 30 min, 1 hour, tomorrow 9:00, custom) and Delete (confirmation, this occurrence or series); tapping opens the task. Notifications use one id per task and `setOnlyAlertOnce`, and alarms for completed, archived or deleted tasks are cancelled, so duplicates don't appear. There is no other background service; WorkManager runs only the optional scheduled backup with a battery-not-low constraint.

## Backup format

A JSON file: `{ format: "taskflow-backup", formatVersion, appVersion, createdAt, counts, sha256, payload }`. `payload` is the JSON of every table (categories, tasks, links, reminders, subtasks, series) and `sha256` is its hash; on restore the hash and counts are checked before anything changes. Restore either replaces all data (after an explicit confirmation) or merges by UUID, remapping local IDs. Automatic backups go to app storage or a user-chosen folder (Storage Access Framework, persisted permission) and keep the newest 10.

## Excel format

Sheet "Tasks", one row per task, columns: ID, Series ID, Title, Description, Due Date, Due Time, Reminder, Priority, Status, Important, Categories, Repeat, Repeat Every, Repeat Unit, Repeat On, Repeat Day Of Month, Repeat Until, Repeat Count, Subtasks (`" | "`-separated, `[x]` marks done), Archived, Created, Modified, Completed On. A second sheet, "Instructions", explains each column. Import accepts common header aliases, Excel date serials and several text date formats; invalid values become warnings and safe defaults, rows without a title are listed as errors and skipped. Rows whose ID exists are added as new copies, update the existing task, or are skipped, as the user chooses. Rows sharing a Series ID become one series.

## Ready for sync (not implemented)

Every syncable row has a random UUID, `createdAt` and `updatedAt`; deletions leave tombstones; the repository is the only writer, so a sync engine can hook in at one place; series and occurrences are separate entities, so occurrences can be merged without rewriting rules. Last-writer-wins per row by `updatedAt`, with tombstones winning over older edits, is the intended conflict policy for a future web or multi-device version.

## Design system

Background `#F4F4F7` light / `#0B0B0E` dark; surfaces in inset rounded groups with hairline dividers; Inter-like system typography with a bold 30–32 sp page title; one accent colour; muted category palette (12 colours) used for check rings, dots, chips and group headers; priority shown only for High (amber flag) and Urgent (rose flag); important as a gold star; overdue in red. Motion is limited to short fades, a sliding segmented control, the check animation (420 ms before the row leaves) and haptic confirmation.
