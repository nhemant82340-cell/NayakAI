package com.nayak.ai.data.ai

import com.nayak.ai.domain.model.AiModelConfig
import com.nayak.ai.domain.model.ChatMessage
import kotlinx.coroutines.flow.Flow

interface AiProvider {
    suspend fun healthCheck(config: AiModelConfig, apiKey: String): Result<String>
    fun streamChat(
        config: AiModelConfig,
        apiKey: String,
        messages: List<ChatMessage>,
        systemPrompt: String
    ): Flow<String>
}
