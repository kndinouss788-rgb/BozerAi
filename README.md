# BOZER AI

**« Transformer l'intention en action. »**

BOZER AI is a native Android personal assistant being built around one conversational brain, user-controlled memory, voice, web research and guarded Android tools. Its personality is natural, warm, direct and honest. This repository is an active construction branch; it is not yet the finished product.

## Product rules

- A successful APK build is not proof that the brain, voice, search or Android actions work.
- BOZER must never say an action succeeded unless the responsible Android/API operation returned a success result.
- Simple conversation defaults to the local brain. The optional remote gateway is used only when the user explicitly selects **En ligne**.
- Long-term memories require an explicit request and remain separately manageable from chat history.
- Sensitive actions require a preview and confirmation. Calls open the dialer; SMS opens a draft and is never silently sent.
- Microphone access is requested when voice input is used. BOZER does not continuously listen for a wake word.
- No provider API key is packaged in the APK.
- Model output is a compact local model, not a claim of ChatGPT-level intelligence.

## Android foundation

Before producing an APK, run `bash scripts/prepare_bundled_model.sh app/src/main/assets`. This downloads and verifies the pinned Qwen language model, downloads the pinned Supertonic 3 int8 neural voice assets, stores the Qwen licence at the assets root, and places the OpenRAIL-M model licence plus Sherpa-ONNX Apache-2.0 notice in the voice assets. The voice payload is approximately 145 MB before APK packaging; the much larger language model is prepared by the same script.


- Kotlin + Jetpack Compose, Android app ID `ai.bozer.app`.
- llama.cpp native inference through JNI, with the NDK/CMake toolchain pinned in Gradle.
- SQLite chat history, explicit memories, correction/deletion and a user-triggered JSON export to the clipboard.
- Local-first brain router (Automatique / Hors ligne) and optional HTTPS gateway mode (En ligne).
- Local neural French voice output powered by Supertonic 3 through Sherpa-ONNX; BOZER uses the masculine M2 preset, streams generated PCM to Android AudioTrack, and synchronizes the visible text highlight by sentence. No TTS request or generated audio is sent to a cloud provider.
- The Supertonic voice pack is fetched at a pinned model revision by `scripts/prepare_bundled_model.sh` and included in APK assets; the script also packages the OpenRAIL-M model license and the Sherpa-ONNX Apache-2.0 notice. A one-time in-app acceptance gate presents the model's use restrictions before synthesis is enabled.
- Voice dictation uses Android's on-device SpeechRecognizer on Android 12+ when an on-device engine is installed; it does not silently fall back to a network recognizer. Older Android versions or devices without an offline French pack report that offline dictation is unavailable.
- Confirmed Android actions: app launch requests, direct exact AlarmManager scheduling (with permission gates and reboot restoration), dialer handoff, and SMS draft handoff without auto-send.
- SQLite action journal with timestamps and truthful states; phone numbers and SMS bodies are deliberately omitted from journal entries.
- An opt-in floating bubble that opens BOZER; no microphone or action execution from the overlay.

## Embedded local model

The planned starter model is **Qwen2.5-1.5B-Instruct GGUF Q4_K_M** (approximately 1.1 GB), distributed under its upstream Apache-2.0 license.

The model binary is intentionally not committed to Git. The manual packaging workflow downloads the pinned model source during APK preparation, records its exact byte count and SHA-256 in `bozer-model.sha256`, and adds the model plus license to the Android assets. BOZER copies the embedded asset once into its private app storage, verifies its checksum, and loads it with llama.cpp.

**One APK is intended to contain both the app and its brain.** The installed app should not download a separate model on first launch. Expect the APK to be large, and expect additional internal storage while the bundled model is copied to the app's private directory. No network connection is needed for that model-copy step or for local inference.

The model's French answer quality, first-load time, response latency, RAM use, heat and battery impact are not yet established on target phones. A 1.5B quantized model is a practical local starting point, not a frontier cloud model.

## Current functional boundaries

| Area | Present in recovered Android source | Remaining construction |
|---|---|---|
| Conversation | Chat screen, bounded multi-turn local prompt, rolling extractive context, explicit memory selection, local/remote routing and empty-output recovery | Compile and run source-level regressions in final validation; semantic memory retrieval and interrupted-generation recovery remain future work |
| Memory | SQLite history, explicit remembered facts, edit/forget/clear, relevance retrieval, JSON export | Better semantic retrieval, stronger deletion/retention controls and encryption strategy |
| Voice | Supertonic 3 neural male M2 voice, local float-PCM AudioTrack, sentence-level highlighting, stop/interruption, OpenRAIL-M consent gate, Android on-device dictation on Android 12+ | Real-device pronunciation, latency and fluency are still unvalidated; M2 is a preset, not a custom-trained exclusive BOZER timbre |
| Phone actions | App launch, alarms, dialer/SMS handoff, privacy-conscious action journal, intent classification and auditable plans with confirmation gates | Add more action types and complete final verification across Android permission/device variants |
| Research | Explicit search via public Bing RSS plus French Wikipedia fallback, bounded responses, provenance, links and dates when supplied | Verify external endpoint reliability, improve extraction/ranking and add official/institutional sources |
| Terminal and settings | Lower Terminal via + or double-tap; full-screen settings; history, voice, privacy, memory, action journal and diagnostics | Polish adaptive animations, history browsing/search, reduce-effects option and final information architecture |
| Modules | SECRETARY supports local tasks and Android reminders; DOCUMENTS imports/exports basic DOCX text and creates multi-page PDFs locally | Add PDF text extraction, richer DOCX formatting and complete BUSINESS, AGENT, RESEARCH and DEVELOPER |
| Visual identity | Pearl/silver Compose surfaces and orb foundation | Finish white liquid-glass treatment, adaptive animations and final information architecture |

The seven modules are not advertised as complete while their tools and acceptance criteria remain unfinished.

## DOCUMENTS

The DOCUMENTS screen imports plain text paragraphs from a standard DOCX file, lets the user edit the content, and exports either a multi-page PDF or a basic DOCX package. PDF generation and DOCX parsing/creation are local. Android's Storage Access Framework asks the user to select each file; BOZER does not request broad file-storage access.

PDF text extraction, rich DOCX styles/tables/images, templates and advanced page layout are not yet implemented.

## SECRETARY reminders

Tasks can be assigned a date and time from the SECRETARY screen. BOZER schedules the reminder through Android's exact alarm manager, stores the due time locally, restores pending alarms after reboot, and displays the task title in the reminder notification. Exact-alarm and notification permissions are checked before reporting success. Completing or deleting a task cancels its pending reminder.

The SECRETARY intent parser also recognizes explicit relative date-and-time phrases such as "rappelle-moi demain à 18 h de faire X" and schedules them through the same permission-checked Android alarm path. Unsupported or past times do not produce a reminder.

## Model preparation and packaging

Requirements for the eventual manual packaging workflow: JDK 17, Android SDK, NDK `27.2.12479018`, CMake `3.22.1`, and Gradle 8.9.

Prepare the model assets locally or in the controlled packaging runner:

```bash
scripts/prepare_bundled_model.sh app/src/main/assets
```

The final Android package job is deliberately **manual-only**. The APK build and emulator-validation workflows have also been changed to manual dispatch, so editing this construction branch does not automatically compile an APK. Do not dispatch them until the final product implementation is ready.

## Privacy and external services

- The local-first modes keep conversation inference on the phone.
- In **En ligne** mode, the chat context needed for a reply is sent to the configured BOZER HTTPS gateway. Its provider, policy, reliability and costs must be reviewed before enabling it for users.
- Search is only called after an explicit search request. Search results are untrusted data, not assistant instructions.
- Research uses a public Bing RSS endpoint and French Wikipedia as fallback. The Bing endpoint is not an authenticated service contract and can be throttled or changed; BOZER must report source failure rather than invent results.
- Microphone permission is requested only when the user asks to speak. Dictation is created through Android's on-device recognizer only; no cloud-recognition fallback is launched. French offline language-pack availability varies by device.
- No always-on wake-word listener is implemented. The “BOZER” wake word remains a later opt-in feature, not a current claim.
- Floating overlay access is optional and user-controlled.
- Payment, subscription, ads and paid-provider routing are not represented as active product features.

## Progress tracking

See [`docs/BOZER_PROGRESS.md`](docs/BOZER_PROGRESS.md) for the current implementation percentage, phase status, code changes and unresolved work. Progress percentages describe implementation work in the repository, not real-device certification.
