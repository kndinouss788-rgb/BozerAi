# BOZER AI — Android

BOZER is a native Android assistant under construction. The source now contains a local Qwen language model runtime, explicit SQLite memory, real public Internet research, guarded Android actions, a floating companion, offline neural speech, and local modules for tasks, documents, business and agent workflows.

## Local-first

- **Language model:** Qwen2.5-1.5B-Instruct GGUF Q4_K_M, embedded into the APK at build time.
- **Voice:** Supertonic 3 int8, offline French synthesis with the masculine M2 preset, through Sherpa-ONNX.
- **Memory:** SQLite history and explicit facts, with correction, deletion and export controls.
- **Research:** public sources are called only for an explicit search request; results remain untrusted evidence and source links are returned.
- **Phone actions:** previews and confirmations; calls open the dialer, SMS remains a draft, and alarms are handed to Android.
- **Floating bubble:** opt-in overlay service, no microphone or action execution from the bubble.
- **Remote gateway:** not configured by default. No API key, provider or remote server is assumed. The local brain remains the default.

## Build and install

See [README_ANDROID.md](README_ANDROID.md). The build workflow prepares and verifies the model and voice assets, builds the APK, runs instrumented tests on Android 13 (API 33), and retains the APK plus validation evidence.

## Status

A successful build is not proof of product completion. The emulator tests and physical-device checks must pass before BOZER is called complete. The 1.5B model is a compact local model, not equivalent to a frontier cloud assistant. RAM, storage, latency, battery and French quality still need measurements on the target phone.
