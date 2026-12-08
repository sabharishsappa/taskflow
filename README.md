# RAM Lens

A lightweight, fully offline Android RAM monitor. Its main experience is a persistent notification with a
horizontal segmented memory bar (apps, system, available), plus a dashboard, per-app list, screen-time and
battery insights, and settings. No internet permission, no analytics, no ads.

Per-app memory and per-app battery figures come from Android's own reports and need a one-time grant:
`adb shell "pm grant com.sappa.ramlens android.permission.DUMP; pm grant com.sappa.ramlens android.permission.PACKAGE_USAGE_STATS"`. Without it the app shows only
what it can measure exactly and says so.

Build: `./gradlew assembleRelease` (CI builds and tests on emulators via `.github/workflows/ram-lens.yml`).
