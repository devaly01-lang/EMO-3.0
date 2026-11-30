# EMO 3.0 Engineering Audit Report

**Audit type:** Source/configuration/static review in the delivery container  
**Build status:** Not compiled here; GitHub Actions build not yet executed  
**Date:** 2026-11-30

## Findings

| Area | Result | Notes |
|---|---|---|
| Project layout | PASS | Android Studio module, Kotlin sources, resources, version catalog and workflow are present. |
| Manifest | PASS | RECORD_AUDIO only; no INTERNET or broad storage permission; landscape activity; no-action-bar theme. |
| SDK configuration | PASS (static) | minSdk 26, compileSdk 35, targetSdk 35, Java 17. Runtime testing on Android 11 remains outstanding. |
| Dependency declarations | REVIEW REQUIRED | AGP 8.9.2 / Gradle 8.11.1 / Kotlin 2.2.10 are selected; LiteRT-LM 0.16.1 requires Kotlin 2.2+ per its release documentation. Vosk and JNA use explicit `@aar` artifacts so native libraries are packaged; coroutines are pinned to 1.11.0. Maven resolution was not possible here. |
| LiteRT-LM API | REVIEWED | Uses documented Engine, EngineConfig, Backend.CPU, ConversationConfig, Contents and synchronous Conversation.sendMessage flow. Runtime model compatibility still needs a device build/test. |
| Vosk API | REVIEWED | Uses Model, Recognizer, acceptWaveForm, result and partialResult with PCM16 16 kHz AudioRecord. Android artifact resolution and runtime microphone test remain outstanding. |
| Vosk model | BUILD-TIME AUTOMATION | Gradle task downloads the official small English model, checks required entries and reads archive contents for CRC verification before packaging. |
| SQLite | PASS (source review) | Separate tables for user memories, conversation history, memory timestamps and memory categories; timestamps and indexes included; duplicate memory insert is ignored; memory writes are transactional and failures are surfaced. |
| TTS | PASS (source review) | Uses TextToSpeech and UtteranceProgressListener for speaking animation callbacks; Urdu gracefully falls back if no Urdu voice is installed. |
| UI | PASS (source review) | Landscape black screen, cyan Canvas eyes, blinking/gaze animation, speaking/listening states, text entry, model import and memory review/delete. |
| Wake phrase | LIMITED | Opt-in Vosk phrase detection runs only while app is foregrounded; it is not a low-power DSP detector and not a background service. |
| Urdu ASR | NOT IMPLEMENTED | No official Vosk Urdu model was identified in the model catalogue. Whisper.cpp integration was not added because a full native build/model could not be validated on Snapdragon 720G in this environment. |
| Gradle wrapper | FALLBACK | `gradle-wrapper.properties` and bootstrap scripts exist. Official `gradle-wrapper.jar` is absent; the custom launchers bootstrap Gradle 8.11.1, and the cloud workflow installs Gradle directly. |
| GitHub Actions | STATIC PASS | Push to main and manual triggers, JDK 17, Android SDK 35/build-tools, Gradle 8.11.1, cloud generation of the official wrapper JAR, assembleDebug, non-empty APK check, rename and artifact upload are configured. Workflow execution is unverified. |
| APK | NOT AVAILABLE | No APK is supplied because no actual compilation was possible in the current environment. |

## Environment blockers

The container had OpenJDK 21 but no Gradle installation, no Android SDK, and no configured Android SDK environment variables. Direct outbound requests for Gradle and Android SDK binary distributions failed because DNS/network access was unavailable. Therefore a real Gradle compile, dependency resolution, emulator/device test and APK packaging could not be performed. The GitHub workflow is the intended cloud build path and has not been represented as successful.

## Static checks performed

- XML resources and manifest parsed for well-formedness.
- YAML syntax inspected and parsed where a YAML parser was available.
- Shell launcher syntax checked with `bash -n`.
- Project file references and key dependency/version declarations inspected.
- Source reviewed for lifecycle cleanup, permission boundaries, offline runtime design and truthful language/model limitations.
- The pure Kotlin configuration/rule-responder files compiled with the container's standalone Kotlin compiler and a lightweight database stub. Rule tests exercised Teach Mode, preference recall, name recall and targeted memory deletion. All project Kotlin sources passed a parser/syntax scan; unresolved Android/Compose/third-party symbols are expected because their SDK and dependency classpaths were unavailable. This is not a full application compile.

## Required post-delivery verification

1. Run the GitHub Actions workflow and confirm a green result plus `EMO_3.0_APK` artifact.
2. Install on OPPO Reno 6 4G / Android 11 and test microphone permission, Vosk model extraction, English transcription, TTS callbacks and landscape UI.
3. Import the licensed Gemma `.litertlm` file and verify CPU model initialization and response generation on the phone.
4. Measure WAKE-mode battery/CPU use before enabling it for extended periods.
