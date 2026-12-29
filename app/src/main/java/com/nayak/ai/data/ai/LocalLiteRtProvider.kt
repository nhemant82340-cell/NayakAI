package com.nayak.ai.data.ai

import com.nayak.ai.domain.model.AiModelConfig
import com.nayak.ai.domain.model.ChatMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.File

/**
 * Pluggable local inference adapter for LiteRT-LM / Gemma / Llama / Qwen / Phi models.
 * Drop in the LiteRT-LM runtime dependency when deploying model binaries on-device.
 */
class LocalLiteRtProvider : AiProvider {

    override suspend fun healthCheck(config: AiModelConfig, apiKey: String): Result<String> {
        val path = config.localFilePath
        return if (!path.isNullOrBlank() && File(path).exists()) {
            Result.success("Local model file ready: ${File(path).name}")
        } else {
            Result.success("Offline fallback ready (import a .task/.litertlm/.gguf file in Local Model Manager)")
        }
    }

    override fun streamChat(
        config: AiModelConfig,
        apiKey: String,
        messages: List<ChatMessage>,
        systemPrompt: String
    ): Flow<String> = flow {
        val last = messages.lastOrNull()?.content.orEmpty()
        val reply = if (!config.localFilePath.isNullOrBlank() && File(config.localFilePath).exists()) {
            "[Local ${config.modelId}] Received: \"$last\". LiteRT-LM runtime hook ready for on-device inference."
        } else {
            "Offline mode active (${config.name}). I can still execute local phone commands like torch, volume, battery, camera, Wi-Fi settings, alarms, and app launching. Import a LiteRT-LM/GGUF model file in Local Model Manager for full offline chat."
        }
        reply.split(" ").forEach { token ->
            emit("$token ")
            delay(25)
        }
    }
}
