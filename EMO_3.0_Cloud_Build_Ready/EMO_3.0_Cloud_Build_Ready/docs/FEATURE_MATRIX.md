# EMO 3.0 Feature Matrix

| Feature | Delivery state | Notes |
|---|---|---|
| Animated cyan eyes | Included | Compose Canvas with blink, gaze, expression and voice state. |
| Voice-synced speaking state | Included | Android TTS utterance callbacks drive the speaking expression. |
| Offline English ASR | Included by cloud build | Vosk small model downloaded at build time and packaged in APK. |
| Urdu text conversation | Included | UI language switch and Urdu rules/phrases. |
| Urdu offline ASR | Not included | No supported official Vosk Urdu model; Whisper.cpp is documented as a future option, not claimed as implemented. |
| Offline TTS | Device-dependent | Android installed voices only; Urdu if a compatible offline voice exists. |
| Basic fallback brain | Included | Rule-based commands and Teach Mode. |
| Long-term memory | Included | SQLite memories, categories, timestamps and conversation history. |
| Gemma 3 1B INT4 | Optional import | LiteRT-LM 0.16.1; user must accept Gemma license and import model. |
| Wake phrase | Limited | Foreground-only Vosk stream; higher battery use than tap-to-listen. |
| Cloud APK build | Configured | GitHub Actions workflow; not yet run. |
