# Urdu offline speech-recognition evaluation

## Vosk

The current Vosk model catalogue lists mobile models for English, Hindi, Persian/Farsi, Arabic and other languages, but no Urdu model. The small English model selected for EMO is listed as a 40 MB lightweight Android/Raspberry Pi model under Apache 2.0. A Hindi or Persian model is not a substitute for Urdu recognition, so EMO does not route Urdu speech through either one.

Reference: https://alphacephei.com/vosk/models

## Whisper.cpp alternative

Whisper is multilingual and includes Urdu in its language set. The official whisper.cpp model table lists the multilingual `tiny` model at about 75 MiB; this is the smallest practical candidate to investigate on a Snapdragon 720G. It would require a native Android CMake/NDK build, a JNI bridge, PCM buffering, model storage/import or APK packaging, and a real-device benchmark. A quantized tiny model may reduce weight storage, but working memory and CPU latency are larger than the model file alone.

References:
- https://github.com/ggml-org/whisper.cpp/blob/master/models/README.md
- https://github.com/openai/whisper/blob/main/whisper/tokenizer.py

## EMO 3.0 decision

Whisper.cpp was not added to this delivery because the current environment cannot download the native source/model or compile and benchmark the NDK/JNI integration. Shipping an untested native pipeline would undermine the requirement for a working, reliable app. EMO therefore provides Urdu text chat and Urdu rule-based replies now, and uses Android's installed offline Urdu TTS voice if one exists. The UI prevents users from starting English Vosk ASR while Urdu mode is selected and explains that Urdu voice input is not bundled. English voice recognition remains local through Vosk.
