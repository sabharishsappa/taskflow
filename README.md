# Sable

A minimalist home screen launcher for Android 8 and later. Kotlin, Jetpack Compose, Material 3. It has no
internet permission.

## Build

Open the folder in Android Studio, or run:

```
./gradlew :app:assembleRelease        # app/build/outputs/apk/release/app-release.apk
./gradlew :app:testDebugUnitTest      # unit tests
./gradlew :app:lintRelease            # lint
```

Release builds use the local debug key unless `signing.properties` exists in the project root:

```
storeFile=/path/to/sable.keystore
storePassword=…
keyAlias=sable
keyPassword=…
```

An update only installs over an older copy signed with the same key.

## Layout

`app/src/main/java/com/sappa/sable`

| Folder | What it holds |
| --- | --- |
| `model` | Settings, app entries, actions. Plain Kotlin with no Android calls |
| `data` | `DataStoreManager` (the only reader and writer of stored data), the codecs, backup |
| `apps` | `AppDiscoveryManager` (what is installed), `AppRepository` (joined with the user's choices), search, sorting, icons |
| `gesture` | `GestureHandler` and the touch detection behind it |
| `system` | `SystemActions` (every call to other apps or to Android), default home app, touch feedback |
| `theme` | `ThemeManager`, colours, type, motion |
| `ui/keypad` | The keypad phone: `KeypadState` (what each key does, plain Kotlin), its screen, keys and pixel icons |
| `ui` | The home screen with every app, drawer, app menu, settings |

`LauncherViewModel` sits between these and the screens. `MainActivity` is the home screen and
`SettingsActivity` the settings, so leaving the settings frees their memory. `testfixture` is a tiny app
that the emulator test installs and removes.

## Decisions worth knowing

- **Two home screens.** The keypad phone is the default and shows up to nine chosen apps. Turning it off in
  the settings gives the home screen with every app. While the phone is on, the settings ask for the
  phone's own screen lock, because they are the way to the other apps.
- **What it can't block.** Other apps can still open from a notification, the recent apps screen or a link.
  Stopping that needs an accessibility service or a managed device.
- **Inbox.** `InboxService` gets notifications only after the user allows it. They stay in memory, and only
  those of chosen apps are shown. Android's own notification panel can't be replaced by an app.

- **App list.** `LauncherApps` callbacks replace package broadcasts. They cover installs, updates,
  removals, disabled apps and work profiles, with no exported receiver. A `<queries>` entry for launchable
  apps replaces `QUERY_ALL_PACKAGES`. The full list is read once per process, then only changed packages.
- **Fast start.** The last app list is kept in a small file and shown first, then corrected.
- **Clock.** A coroutine sleeps until the next minute, and stops while the home screen is hidden.
- **Drawer.** It stays composed but is not placed while closed, so opening it builds nothing.
- **Double tap.** An app can't turn the screen off without an accessibility service or device admin.
  "Rest screen" goes black at minimum brightness and lets the phone lock at its own timeout.
- **Notifications by gesture.** Android has no public call for it. The one used is reached by reflection
  and shows a message if a phone doesn't have it.
- **Recent and most used apps.** Counted from launches inside Sable, only while a setting uses them.
- **Swipes near the screen edges** are left to Android's own gestures.

## Tests

`ci/ui_test.py` installs a build on an emulator and uses it like a person: default home, drawer, search, app
menu, hiding, renaming, installs and removals, gestures, themes, restarts, rotation and a leak check.
GitHub Actions runs it on Android 8, 11, 14, 16 and 17.
