package com.emo.assistant

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

class OfflineVoiceOutput(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onStatus: (String) -> Unit
) : TextToSpeech.OnInitListener {
    private var engine: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    @Volatile private var ready = false
    @Volatile private var selectedLanguage = AppLanguage.ENGLISH
    @Volatile private var pendingText: String? = null

    init {
        engine?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = onSpeakingChanged(true)
            override fun onDone(utteranceId: String?) = onSpeakingChanged(false)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                onSpeakingChanged(false)
                onStatus("The installed voice could not speak this response.")
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                onSpeakingChanged(false)
                onStatus("Text-to-speech error ($errorCode). Check the phone's offline voice settings.")
            }
        })
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            onStatus("Text-to-speech is unavailable on this phone.")
            return
        }
        ready = true
        applyLanguage()
        pendingText?.also { pendingText = null; speak(it) }
    }

    fun setLanguage(language: AppLanguage) {
        selectedLanguage = language
        if (ready) applyLanguage()
    }

    private fun applyLanguage() {
        val requestedLocale = if (selectedLanguage == AppLanguage.URDU) Locale("ur", "PK") else Locale.US
        val tts = engine ?: return
        val languageResult = tts.setLanguage(requestedLocale)
        val offlineVoice = tts.voices
            ?.filter { it.locale.language == requestedLocale.language && !it.isNetworkConnectionRequired }
            ?.maxByOrNull { it.quality }
        if (offlineVoice != null) {
            tts.voice = offlineVoice
            tts.setSpeechRate(0.96f)
            tts.setPitch(1.02f)
            onStatus(if (selectedLanguage == AppLanguage.URDU) "Offline Urdu voice ready." else "Offline English voice ready.")
            return
        }

        if (selectedLanguage == AppLanguage.URDU) {
            val englishVoice = tts.voices
                ?.filter { it.locale.language == "en" && !it.isNetworkConnectionRequired }
                ?.maxByOrNull { it.quality }
            if (englishVoice != null) tts.voice = englishVoice else tts.setLanguage(Locale.US)
            onStatus("No compatible offline Urdu voice is installed. Urdu text works; speech uses an available English voice if present.")
        } else {
            if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                onStatus("No compatible English voice is installed. Install an offline English voice in Android settings.")
            } else {
                onStatus("No offline English voice was found. Install one in Android settings for fully offline speech.")
            }
        }
    }

    fun speak(text: String) {
        if (!ready) {
            pendingText = text
            return
        }
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f) }
        engine?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "emo-${UUID.randomUUID()}")
    }

    fun stop() {
        engine?.stop()
        onSpeakingChanged(false)
    }

    fun shutdown() {
        stop()
        engine?.shutdown()
        engine = null
        ready = false
    }
}
