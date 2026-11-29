# BOZER — Neural voice pack

## Runtime

- Engine: Sherpa-ONNX v2.0.3, Android/JNI, CPU provider.
- Neural model: Supertonic 3 int8, pinned to `csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11` revision `cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4`.
- Language: French (`fr`).
- Speaker: masculine preset M2 (`sid=6`).
- Initial profile: 2 CPU threads, 6 inference steps, speed 0.96.
- Audio path: generated float PCM is streamed directly to Android `AudioTrack`; the response is split into sentences so the visible chat highlight can follow spoken segments. New speech cancels the old generation and flushes the active track.
- No TTS HTTP client, external TTS service, or runtime model download exists in the voice class.

## APK preparation

Run:

```bash
bash scripts/prepare_bundled_model.sh app/src/main/assets
```

The script prepares the existing pinned Qwen GGUF model and downloads these Supertonic assets into `app/src/main/assets/bozer-voice`:

- `duration_predictor.int8.onnx`
- `text_encoder.int8.onnx`
- `vector_estimator.int8.onnx`
- `vocoder.int8.onnx`
- `tts.json`
- `unicode_indexer.bin`
- `voice.bin`

The script pins the model revision, checks minimum file sizes, writes a local `SHA256SUMS` manifest, and packages the original model licence and the Sherpa-ONNX licence. Gradle leaves the ONNX, BIN and JSON assets uncompressed.

## Licence and user notice

- Sherpa-ONNX runtime code: Apache License 2.0.
- Supertonic 3 model weights: BigScience OpenRAIL-M. The full licence is packaged as `bozer-voice/OPENRAIL-M-LICENSE.txt`.
- The app presents a consent dialog before loading or using the neural voice. Acceptance is stored locally in the Activity's private preferences.
- The licence's use restrictions apply to every recipient of the distributed model. The interface states that the speech is AI-generated and summarizes key prohibited uses; the full licence is available from the same dialog.

## Boundaries

- M2 is a pre-trained male voice preset selected as BOZER's default signature. It is not a custom voice trained exclusively for BOZER and it does not imitate a named person.
- Supertonic 3 supports French and 30 other languages. The model package is approximately 145 MB before APK packaging.
- Two CPU threads and six inference steps are initial defaults, not a verified performance guarantee. Latency, pronunciation and smoothness still need real-device listening and memory checks on target Android phones.
- Dictation is a separate feature: Android 12+ uses `SpeechRecognizer.createOnDeviceSpeechRecognizer`; when an offline French engine/pack is unavailable, BOZER does not switch to a network recognizer.
- No Android build, package download, automated test or physical-device audio test was executed as part of this code change.
