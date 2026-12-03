# Auto Voice Typing

Offline voice typing for Android that works alongside your normal keyboard.

- Tap a text box: it starts listening and types what you say, with punctuation and capitals.
- Type on your keyboard: listening pauses. Stop typing for 2 seconds: it listens again.
- A moment later, an offline AI model (Qwen 2.5 1.5B Instruct via llama.cpp) swaps in a cleaned-up version: fillers removed, grammar fixed, self-corrections applied. Can be switched off in the app.
- Password boxes are never listened to. A notification lets you turn it off or on.

How it works: an accessibility service notices focused text boxes and keystrokes and inserts text; a microphone foreground service runs [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) with the Moonshine base English model and Silero voice activity detection. The clean-up prompt is in `app/src/main/assets/polish/`, the llama.cpp bridge in `app/src/main/cpp/`, and `polish-test/` runs the same code on sample phrases in CI. CI downloads the engines and models at build time (see `.github/workflows/offline-voice.yml`).

Download: [auto-voice-typing-latest release](../../../releases/tag/auto-voice-typing-latest).
