package com.emo.assistant

enum class FaceExpression {
    IDLE, LISTENING, THINKING, SPEAKING, HAPPY
}

enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "EN"), URDU("ur", "اردو");

    fun next(): AppLanguage = if (this == ENGLISH) URDU else ENGLISH
}

data class ChatLine(val role: String, val text: String, val timestamp: Long)

data class MemoryItem(
    val id: Long,
    val content: String,
    val category: String,
    val createdAt: Long
)

data class EmoUiState(
    val status: String = "EMO is ready",
    val latestReply: String = "Tap my face or the microphone to talk.",
    val expression: FaceExpression = FaceExpression.IDLE,
    val isListening: Boolean = false,
    val isWakeMode: Boolean = false,
    val isThinking: Boolean = false,
    val isSpeaking: Boolean = false,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val aiReady: Boolean = false,
    val aiStatus: String = "Gemma not imported",
    val speechReady: Boolean = false,
    val memories: List<MemoryItem> = emptyList()
)
