package com.emo.assistant

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Optional on-device Gemma runtime. No network calls are made by this class. */
class OfflineAIEngine {
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    suspend fun load(modelFile: File, cacheDir: File) = withContext(Dispatchers.IO) {
        require(modelFile.isFile && modelFile.length() > 50_000_000L) { "The selected file does not look like a complete Gemma .litertlm model." }
        closeInternal()
        val candidate = Engine(
            EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU(threadCount = 4),
                maxNumTokens = 2048,
                cacheDir = cacheDir.absolutePath
            )
        )
        try {
            candidate.initialize()
            val session = candidate.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(
                        "You are EMO 3.0, a calm, mature, friendly and emotionally aware personal robot assistant. " +
                            "Be truthful, concise, warm and useful. Default to short answers. Never claim to have performed an action you did not perform. " +
                            "Follow the language requested in each user message (English or Urdu). Use relevant user memories naturally."
                    ),
                    samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.7),
                    maxOutputToken = 256
                )
            )
            engine = candidate
            conversation = session
        } catch (error: Throwable) {
            runCatching { candidate.close() }
            throw error
        }
    }

    suspend fun reply(prompt: String): String = withContext(Dispatchers.IO) {
        val active = conversation ?: error("Gemma is not loaded.")
        active.sendMessage(prompt).text.trim().ifBlank { "I couldn't form a response. Please try again." }
    }

    fun isLoaded(): Boolean = engine != null && conversation != null

    @Synchronized
    fun close() = closeInternal()

    private fun closeInternal() {
        runCatching { conversation?.close() }
        conversation = null
        runCatching { engine?.close() }
        engine = null
    }
}
