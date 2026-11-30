# Third-party notices

## Vosk speech-recognition model

EMO's cloud build downloads `vosk-model-small-en-us-0.15` from the official Vosk model host and packages it as an offline app asset. The Vosk model catalogue identifies this model as Apache License 2.0. The model is not stored in this source ZIP; it is fetched and integrity-checked during the Android build.

Project/model catalogue: https://alphacephei.com/vosk/models  
License text: https://www.apache.org/licenses/LICENSE-2.0

## Vosk Android runtime

`com.alphacephei:vosk-android:0.3.75` is used for local Vosk recognition. The upstream project is available at https://github.com/alphacep/vosk-api.

## Java Native Access (JNA)

`net.java.dev.jna:jna:5.18.1@aar` is included as Vosk's native bridge. JNA is dual-licensed under Apache License 2.0 or LGPL 2.1 or later; this project uses it under Apache License 2.0. https://github.com/java-native-access/jna

## LiteRT-LM

`com.google.ai.edge.litertlm:litertlm-android:0.16.1` is used as the optional local inference runtime. The published package is Apache License 2.0. https://github.com/google-ai-edge/LiteRT-LM

## Gemma 3 1B INT4 model weights

No Gemma model weights are included or redistributed by this project. Users independently obtain and import the model after reviewing and accepting the Gemma license and prohibited-use policy. https://ai.google.dev/gemma/terms
