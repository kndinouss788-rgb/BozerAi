# BOZER Android build

## Requirements
- JDK 17
- Android SDK, platform 35 and platform-tools
- Android NDK 27.2.12479018
- CMake 3.22.1
- Gradle 8.9

## Prepare the embedded assets
```bash
bash scripts/prepare_bundled_model.sh app/src/main/assets
mkdir -p app/libs
curl --fail --location --retry 5 \
  https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar \
  -o app/libs/sherpa-onnx-2.0.3.aar
```

The preparation script pins the Qwen GGUF and Supertonic voice revisions, verifies the language-model SHA-256 and size, and retains the model and voice licenses.

## Build
```bash
gradle :app:assembleDebug testDebugUnitTest --no-daemon
```

The debug APK is test-signed by Android Gradle Plugin. It contains the language model and voice assets. It does not download the model separately on first launch. The app copies the GGUF to private storage and verifies it before loading.

## Remote mode
The build does not configure a remote gateway by default. To configure an endpoint intentionally, set the Gradle property `BOZER_GATEWAY_URL` when building. No provider key is packaged. The default Automatic and Offline modes use the local brain.

## Validation
The GitHub Android validation workflow runs real model inference, memory/search tests, Android action and permission tests, floating-bubble tests, voice tests, and a process-restart test. Emulator evidence does not prove behavior or performance on a physical Android 13 phone.

The Android validation workflow runs on the integration branch and main; all required evidence is retained as GitHub Actions artifacts.
