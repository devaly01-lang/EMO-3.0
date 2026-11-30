# EMO 3.0 — Android Offline Robot Assistant

EMO 3.0 is a native Kotlin + Jetpack Compose Android application for an OPPO Reno 6 4G / Android 11. It uses a local Vosk English speech model, Android's installed TextToSpeech voices, SQLite memory, and an optional imported Gemma 3 1B INT4 model through LiteRT-LM.

## What works without internet

- Landscape, black OLED-style robot face with animated cyan eyes.
- Tap the face or MIC to listen; Vosk performs English speech recognition locally.
- English and Urdu text conversation modes in the interface and rule-based responder.
- Basic offline commands: greetings, identity, time/date, help, simple facts, Teach Mode, memory recall and memory deletion.
- SQLite memory and conversation history persist locally.
- Android TextToSpeech selects an installed offline voice where possible. Urdu speech is used only if the phone's TTS engine has an offline Urdu voice installed; otherwise the app explains the limitation and may use an available English offline voice.
- No `INTERNET` permission is declared. Ordinary conversations do not contact a server.

## Model handling

### Vosk English ASR

The small English Vosk model `vosk-model-small-en-us-0.15` (Apache 2.0, approximately 40 MB model download) is fetched from the official Vosk model host during the Gradle `preBuild` task. The build verifies that required model files exist and reads the archive entries to trigger ZIP CRC checks. The archive is bundled in the APK as an asset and unpacked into app-private storage on first launch. After installation, speech recognition is offline.

The cloud workflow needs internet access during build to resolve Gradle dependencies and fetch the model archive. No runtime network permission is included.

### Gemma 3 1B INT4

Gemma is **not bundled** in the project or APK. The model file is roughly 584 MB and is distributed under the Gemma license. The model owner requires users to review and accept the license before accessing the files. This app therefore uses Android's file picker to import `gemma3-1b-it-int4.litertlm` into private app storage. Once imported and loaded, inference runs locally on the CPU using LiteRT-LM 0.16.1. The imported model is kept in app-private storage and EMO attempts to load it automatically on later launches.

Official model repository: https://huggingface.co/litert-community/Gemma3-1B-IT

Before downloading, sign in to Hugging Face if requested and accept the Gemma license terms. Download the file named `gemma3-1b-it-int4.litertlm` (not a `.task` file). The app checks the imported file size and reports runtime load errors. The rule-based assistant remains available if the model is absent or cannot load.

### Urdu offline speech recognition

The official Vosk model catalogue lists Hindi, Persian/Farsi, Arabic and several other languages but does not list a supported Urdu model. Whisper.cpp is a plausible future offline route: Whisper includes Urdu, and the multilingual tiny model is about 75 MiB. However, it requires a separate native NDK/JNI build and its real-world speed/accuracy has not been validated on the Snapdragon 720G in this project. See [the Urdu ASR evaluation](docs/URDU_ASR_EVALUATION.md). To avoid falsely promising Urdu ASR, EMO 3.0 currently supports Urdu text input and Urdu rule-based replies; the app prevents starting English Vosk recognition in Urdu mode. Urdu TTS is conditional on a compatible offline voice being installed on the phone.

## Wake phrase behaviour and battery

The optional WAKE mode listens for “Hey EMO” using the Vosk recognizer while the app is open and in the foreground. It is opt-in and stops when the user taps STOP or leaves the activity. It is **not** a DSP/low-power hardware wake-word detector and is not designed for background or screen-off listening; continuous recognition can use more CPU and battery. Leave WAKE off when it is not needed. Normal tap-to-listen is the recommended mode.

## Device and build settings

- Minimum SDK: 26
- Compile SDK: 35
- Target SDK: 35
- Java: 17
- Kotlin: 2.2.10
- Android Gradle Plugin: 8.9.2
- Gradle: 8.11.1
- ABIs: arm64-v8a and armeabi-v7a
- Primary backend: CPU, four threads for Gemma

The OPPO Reno 6 4G is supported by the app's minimum/API settings. Gemma is optional and may be slow or memory-intensive on a Snapdragon 720G; the lightweight Vosk model and fallback responder are the default experience.

## Open in Android Studio

1. Extract the project ZIP.
2. Open the extracted `EMO_3.0_Cloud_Build_Ready` folder in Android Studio.
3. Allow Android Studio to download the configured Gradle distribution and dependencies, then wait for Gradle sync.
4. Run the `app` configuration on the phone. Grant microphone permission when prompted.

The project includes `gradlew` and `gradlew.bat` bootstrap launchers plus `gradle/wrapper/gradle-wrapper.properties`. The official binary `gradle-wrapper.jar` could not be included in this delivery environment because external binary downloads were blocked. The launchers bootstrap the pinned Gradle 8.11.1 distribution themselves. In the cloud build, `gradle/actions/setup-gradle` provisions Gradle 8.11.1, the workflow generates the official wrapper JAR on the runner, and then builds through that wrapper.

## Four-step GitHub cloud build (no coding)

1. **Download and extract** `EMO_3.0_Cloud_Build_Ready.zip` on your computer.
2. Go to https://github.com/new, create a free repository named `EMO-3.0`, choose **Public** or **Private**, and click **Create repository**. On the new repository page choose **Add file → Upload files**. Drag the *contents* of the extracted project folder (including the hidden `.github` folder) into the upload area, then click **Commit changes**. The default branch should be `main`.
3. Open the repository's **Actions** tab. Select **EMO 3.0 Android Cloud Build**. A push to `main` starts it automatically. If needed, click **Run workflow → Run workflow**.
4. Wait for the run to show a green check. Open the completed run, scroll to **Artifacts**, click **EMO_3.0_APK**, extract the downloaded artifact ZIP, and install `EMO_3.0.apk` on your OPPO phone. If Android asks, allow installation from that browser/file manager.

If the build fails, open the failed Actions run and view the **Build debug APK** step's log. The project owner can share that log for diagnosis; no source editing should be needed for normal use.

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for dependency and model attribution.

## Privacy and permissions

- The only runtime permission requested is `RECORD_AUDIO`.
- Model imports use Android's Storage Access Framework file picker; there is no broad storage permission.
- No internet permission is declared in the manifest.
- Memories and conversation history are stored in the app's private SQLite database. Clearing app data or uninstalling the app removes them.
- The app does not upload speech, memories, prompts, or model files.

## Important limitations

- This is a debug APK pipeline, not a Play Store release/signing pipeline.
- Urdu ASR is not implemented; do not interpret Urdu language selection as Urdu voice recognition.
- The WAKE recognizer is foreground-only and not low-power.
- Gemma requires a separate license acceptance and model import. CPU inference on this mid-range phone may be slower than on newer flagship hardware.
- The APK has not been compiled in the delivery environment because Java 17, Android SDK, Gradle and outbound binary downloads were unavailable. The cloud workflow is included but has not yet been run, so no successful build is claimed.
