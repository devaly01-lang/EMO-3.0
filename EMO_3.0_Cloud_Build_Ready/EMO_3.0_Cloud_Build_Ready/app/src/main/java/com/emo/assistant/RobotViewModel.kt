package com.emo.assistant

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class RobotViewModel(application: Application) : AndroidViewModel(application) {
    private val database = MemoryDatabase(application)
    private val responder = RuleBasedResponder(database)
    private val aiEngine = OfflineAIEngine()
    private val _uiState = MutableStateFlow(EmoUiState())
    val uiState: StateFlow<EmoUiState> = _uiState.asStateFlow()

    private val voice = OfflineVoiceOutput(
        application,
        onSpeakingChanged = { speaking ->
            _uiState.value = _uiState.value.copy(
                isSpeaking = speaking,
                expression = if (speaking) FaceExpression.SPEAKING else if (_uiState.value.isListening) FaceExpression.LISTENING else FaceExpression.IDLE
            )
            if (!speaking && resumeWakeAfterSpeech && wakeModeEnabled) {
                resumeWakeAfterSpeech = false
                speech.start(wakeMode = true)
                _uiState.value = _uiState.value.copy(isListening = true, isWakeMode = true, expression = FaceExpression.LISTENING, status = "Wake phrase active while EMO is open: say ‘Hey EMO’")
            }
        },
        onStatus = { status -> _uiState.value = _uiState.value.copy(status = status) }
    )
    private val speech = OfflineSpeechController(
        application,
        onPartial = { text -> _uiState.value = _uiState.value.copy(latestReply = text, status = "Listening…") },
        onFinal = { text ->
            _uiState.value = _uiState.value.copy(isListening = false, isWakeMode = wakeModeEnabled, expression = FaceExpression.THINKING)
            sendMessage(text)
        },
        onWake = {
            _uiState.value = _uiState.value.copy(isListening = true, expression = FaceExpression.LISTENING, status = "I heard you. What would you like?")
        },
        onError = { error ->
            wakeModeEnabled = false
            resumeWakeAfterSpeech = false
            _uiState.value = _uiState.value.copy(isListening = false, isWakeMode = false, expression = FaceExpression.IDLE, status = error)
        }
    )
    @Volatile private var speechReady = false
    @Volatile private var wakeModeEnabled = false
    @Volatile private var resumeWakeAfterSpeech = false

    init {
        refreshMemories()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                speech.prepareModel()
                speechReady = true
                _uiState.value = _uiState.value.copy(speechReady = true, status = "Offline English voice recognition ready")
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(status = "Speech model setup failed: ${error.message}")
            }
        }
        val savedModel = File(application.filesDir, "models/gemma3-1b-it-int4.litertlm")
        if (savedModel.isFile && savedModel.length() > 50_000_000L) {
            viewModelScope.launch {
                _uiState.value = _uiState.value.copy(status = "Loading your saved Gemma model…", aiStatus = "Found imported model in private storage")
                try {
                    aiEngine.load(savedModel, application.cacheDir)
                    _uiState.value = _uiState.value.copy(aiReady = true, aiStatus = "Gemma 3 1B INT4 loaded · CPU", status = "Gemma is ready · all inference stays on this phone")
                } catch (error: Exception) {
                    _uiState.value = _uiState.value.copy(aiReady = false, aiStatus = "Saved Gemma could not load: ${error.message}", status = "Basic offline mode is ready")
                }
            }
        }
    }

    fun onMicrophonePermissionDenied() {
        _uiState.value = _uiState.value.copy(status = "Microphone permission is needed for voice input. You can still type to EMO.")
    }

    fun startListening(wakeMode: Boolean = false) {
        viewModelScope.launch {
            if (!speechReady) {
                _uiState.value = _uiState.value.copy(status = "Preparing the offline English speech model…")
                withContext(Dispatchers.IO) {
                    try { speech.prepareModel(); speechReady = true } catch (error: Exception) {
                        _uiState.value = _uiState.value.copy(status = "Speech model error: ${error.message}")
                    }
                }
            }
            if (speechReady) {
                wakeModeEnabled = wakeMode
                resumeWakeAfterSpeech = false
                voice.stop()
                _uiState.value = _uiState.value.copy(
                    isListening = true,
                    isWakeMode = wakeMode,
                    expression = FaceExpression.LISTENING,
                    status = if (wakeMode) "Wake phrase active while EMO is open: say ‘Hey EMO’" else "Listening offline…"
                )
                speech.start(wakeMode)
            }
        }
    }

    fun onAppBackgrounded() = stopListening()

    fun stopListening() {
        wakeModeEnabled = false
        resumeWakeAfterSpeech = false
        speech.stop()
        _uiState.value = _uiState.value.copy(isListening = false, isWakeMode = false, expression = FaceExpression.IDLE, status = "Listening stopped")
    }

    fun notifyVoiceInputUnavailable() {
        val urdu = _uiState.value.language == AppLanguage.URDU
        _uiState.value = _uiState.value.copy(
            status = if (urdu) "اردو آف لائن وائس اِن پٹ شامل نہیں۔ اردو میں ٹائپ کریں یا انگریزی موڈ منتخب کریں۔"
            else "Offline voice input is unavailable. You can type to EMO."
        )
    }

    fun toggleLanguage() {
        val next = _uiState.value.language.next()
        if (next == AppLanguage.URDU && _uiState.value.isListening) stopListening()
        voice.setLanguage(next)
        _uiState.value = _uiState.value.copy(language = next, status = if (next == AppLanguage.URDU) "Urdu conversation mode. Offline Urdu speech recognition is not bundled." else "English conversation mode")
    }

    fun sendMessage(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            val shouldResumeWake = wakeModeEnabled
            resumeWakeAfterSpeech = false
            if (shouldResumeWake || _uiState.value.isListening) speech.stop()
            voice.stop()
            resumeWakeAfterSpeech = shouldResumeWake
            _uiState.value = _uiState.value.copy(latestReply = clean, isThinking = true, isSpeaking = false, expression = FaceExpression.THINKING, status = "Thinking offline…")
            withContext(Dispatchers.IO) { database.saveMessage("user", clean) }
            val language = _uiState.value.language
            var answer = try {
                withContext(Dispatchers.IO) { responder.respond(clean, language) }
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(status = "Local memory/storage error: ${error.message}")
                if (language == AppLanguage.URDU) "معذرت، میں مقامی یادداشت تک رسائی نہیں کر سکا، اس لیے محفوظ ہونے کی تصدیق نہیں کر سکتا۔"
                else "I couldn't access local memory, so I can't confirm that this information was saved."
            }
            val usedGemma = answer == null && aiEngine.isLoaded()
            if (usedGemma) {
                try {
                    val memoryContext = withContext(Dispatchers.IO) {
                        val allMemories = database.getMemories()
                        val terms = clean.lowercase().split(Regex("[\\s,?!؟۔]+"))
                            .map { it.trim('.', '!', '?', '،', '؛') }.filter { it.length >= 3 }
                        val relevant = allMemories.filter { memory ->
                            terms.any { term -> memory.content.contains(term, ignoreCase = true) }
                        }
                        val selected = (relevant + allMemories.filterNot { it in relevant }).take(12)
                        selected.joinToString("\n") { "- [${it.category}] ${it.content}" }.ifBlank { "No saved memories." }
                    }
                    val history = withContext(Dispatchers.IO) {
                        database.recentHistory(8).joinToString("\n") { "${it.role}: ${it.text}" }
                    }
                    val languageInstruction = if (language == AppLanguage.URDU) "Reply in natural Urdu." else "Reply in natural English."
                    val prompt = "$languageInstruction\nUse this long-term memory only when relevant:\n$memoryContext\n\nRecent conversation:\n$history\n\nUser: $clean\nEMO:"
                    answer = aiEngine.reply(prompt)
                } catch (error: Exception) {
                    answer = if (language == AppLanguage.URDU) "ماڈل میں مسئلہ آیا ہے، اس لیے میں بنیادی آف لائن موڈ استعمال کر رہا ہوں۔" else "I had trouble using Gemma, so I'm switching to basic offline mode."
                    _uiState.value = _uiState.value.copy(aiStatus = "Gemma error: ${error.message}")
                }
            }
            val finalAnswer = answer ?: responder.fallback(language)
            withContext(Dispatchers.IO) { database.saveMessage("assistant", finalAnswer) }
            refreshMemories()
            _uiState.value = _uiState.value.copy(
                latestReply = finalAnswer,
                isThinking = false,
                expression = FaceExpression.HAPPY,
                status = if (usedGemma && aiEngine.isLoaded()) "Gemma 3 1B · offline" else "Offline assistant ready"
            )
            voice.speak(finalAnswer)
        }
    }

    fun importGemmaModel(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(status = "Importing Gemma model…", aiStatus = "Copying model into private app storage")
            try {
                val modelFile = withContext(Dispatchers.IO) {
                    val destination = File(getApplication<Application>().filesDir, "models/gemma3-1b-it-int4.litertlm")
                    destination.parentFile?.mkdirs()
                    val temporary = File(destination.parentFile, "${destination.name}.importing")
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        temporary.outputStream().buffered().use { output -> input.copyTo(output) }
                    } ?: error("Android could not open the selected model file.")
                    require(temporary.length() > 50_000_000L) { "The selected file is too small to be the Gemma 3 1B INT4 model." }
                    if (destination.exists()) destination.delete()
                    check(temporary.renameTo(destination)) { "Could not move the imported model into app storage." }
                    destination
                }
                _uiState.value = _uiState.value.copy(status = "Loading Gemma on CPU…", aiStatus = "Model copied; initializing LiteRT-LM")
                aiEngine.load(modelFile, getApplication<Application>().cacheDir)
                _uiState.value = _uiState.value.copy(aiReady = true, aiStatus = "Gemma 3 1B INT4 loaded · CPU", status = "Gemma is ready · all inference stays on this phone")
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(aiReady = false, aiStatus = "Gemma unavailable: ${error.message}", status = "Gemma could not be loaded. Basic offline mode remains available.")
            }
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            database.deleteMemory(id)
            refreshMemories()
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch(Dispatchers.IO) {
            database.clearMemories()
            refreshMemories()
        }
    }

    private fun refreshMemories() {
        viewModelScope.launch(Dispatchers.IO) {
            val items = database.getMemories()
            _uiState.value = _uiState.value.copy(memories = items)
        }
    }

    override fun onCleared() {
        speech.close()
        voice.shutdown()
        aiEngine.close()
        database.close()
        super.onCleared()
    }
}
