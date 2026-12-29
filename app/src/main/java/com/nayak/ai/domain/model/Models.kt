package com.nayak.ai.domain.model

enum class AiProviderType(val displayName: String, val defaultBaseUrl: String) {
    OPENAI_COMPATIBLE("OpenAI-Compatible", "https://openrouter.ai/api/v1"),
    CUSTOM_REST("Custom REST API", ""),
    GEMINI("Google Gemini", "https://generativelanguage.googleapis.com/v1beta"),
    CLAUDE("Anthropic Claude", "https://api.anthropic.com/v1"),
    LITERT_LM("LiteRT-LM (Local)", "local://litert"),
    LOCAL_LLM("Local LLM (Gemma/Llama/Qwen/Phi)", "local://gguf")
}

data class AiModelConfig(
    val id: String,
    val name: String,
    val providerType: AiProviderType,
    val baseUrl: String,
    val modelId: String,
    val temperature: Float = 0.7f,
    val maxTokens: Int = 1024,
    val isLocal: Boolean = false,
    val localFilePath: String? = null,
    val isEnabled: Boolean = true,
    val isFallback: Boolean = false
)

data class ChatMessage(
    val id: Long = 0,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val modelName: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class MemoryItem(
    val id: Long = 0,
    val key: String,
    val value: String,
    val category: String = "Preference",
    val updatedAt: Long = System.currentTimeMillis()
)

data class ActivityLog(
    val id: Long = 0,
    val action: String,
    val detail: String,
    val status: String, // "SUCCESS", "PENDING_USER", "CANCELLED", "ERROR"
    val timestamp: Long = System.currentTimeMillis()
)

data class PendingConfirmation(
    val title: String,
    val message: String,
    val recipient: String? = null,
    val body: String? = null,
    val onConfirm: () -> Unit
)
