# Offline Voice

A voice keyboard for Android that works fully offline. The Vosk small English model is bundled in the APK (downloaded by CI at build time, see `.github/workflows/offline-voice.yml`).

- When a text box is focused, the keyboard starts listening and types what you say.
- Tap **⌨ Type** to switch back to your normal keyboard; listening stops.
- Password fields never start listening on their own.
- The app screen also has a simple dictate-and-copy box.

Download: [offline-voice-latest release](../../../releases/tag/offline-voice-latest).
