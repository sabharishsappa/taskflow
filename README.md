<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# VoiceScribe

Native Android voice-to-text dictation app (with a voice keyboard) powered by Firebase AI Logic.

## Download

Every push to `main` is built by GitHub Actions. Grab the APK from the [Latest build release](../../releases/tag/latest).

## Firebase config

Transcription needs your Firebase project config. `app/google-services.json` is not committed; instead add its contents as a repository secret named `GOOGLE_SERVICES_JSON` (Settings → Secrets and variables → Actions) and the build will include it.

---

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/38cd8ced-bb43-4e85-b8e0-8753c233bfae

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.
