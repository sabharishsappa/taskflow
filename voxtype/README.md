# VoxType (offline)

Automatic hands-free dictation for Android that runs fully offline. Originally an AI Studio app that sent audio to Gemini; this version keeps VoxType's design, floating status pill and behaviour, and swaps the cloud for on-device models:

- **Speech to text:** Moonshine base English via [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), with Silero voice activity detection.
- **AI clean-up (optional):** Qwen 2.5 1.5B Instruct via [llama.cpp](https://github.com/ggml-org/llama.cpp). Raw text is typed straight away, then replaced with a tidied version (fillers removed, self-corrections applied, grammar fixed).

Focusing a text box starts listening; typing pauses it; it resumes 2 s after you stop typing. Password fields are ignored. No API key. The clean-up model (1.1 GB) is downloaded once from inside the app, because a 1.3 GB APK will not install on many phones; after that everything runs offline.

CI (`.github/workflows/voxtype.yml`) downloads the engines and models and publishes the APK to the [voxtype-latest release](../../../releases/tag/voxtype-latest). The clean-up prompt is in `app/src/main/assets/polish/`; it is shared with `offline-voice/`, whose CI job tests it on sample phrases.
