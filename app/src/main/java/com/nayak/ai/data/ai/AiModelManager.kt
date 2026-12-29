package com.nayak.ai.data.ai

import com.nayak.ai.data.local.AiModelDao
import com.nayak.ai.data.local.AiModelEntity
import com.nayak.ai.data.security.SecureKeyStore
import com.nayak.ai.domain.model.AiModelConfig
import com.nayak.ai.domain.model.AiProviderType
import com.nayak.ai.domain.model.ChatMessage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AiModelManager(
    private val dao: AiModelDao,
    private val keyStore: SecureKeyStore
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val providers: Map<AiProviderType, AiProvider> = mapOf(
        AiProviderType.OPENAI_COMPATIBLE to OpenAiCompatibleProvider(httpClient),
        AiProviderType.CUSTOM_REST to OpenAiCompatibleProvider(httpClient),
        AiProviderType.GEMINI to GeminiProvider(httpClient),
        AiProviderType.CLAUDE to ClaudeProvider(httpClient),
        AiProviderType.LITERT_LM to LocalLiteRtProvider(),
        AiProviderType.LOCAL_LLM to LocalLiteRtProvider()
    )

    val models: Flow<List<AiModelConfig>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun saveModel(config: AiModelConfig, apiKey: String?) {
        dao.upsert(config.toEntity())
        if (apiKey != null && !config.isLocal) {
            keyStore.saveApiKey(config.id, apiKey)
        }
    }

    suspend fun deleteModel(id: String) {
        dao.deleteById(id)
        keyStore.deleteApiKey(id)
    }

    fun getApiKey(id: String): String = keyStore.getApiKey(id)

    suspend fun testConnection(config: AiModelConfig): Result<String> {
        val provider = providers[config.providerType] ?: LocalLiteRtProvider()
        return provider.healthCheck(config, keyStore.getApiKey(config.id))
    }

    fun streamWithFallback(
        primary: AiModelConfig,
        fallback: AiModelConfig?,
        messages: List<ChatMessage>,
        systemPrompt: String
    ): Flow<String> = flow {
        val primaryProvider = providers[primary.providerType] ?: LocalLiteRtProvider()
        val primaryKey = keyStore.getApiKey(primary.id)
        primaryProvider.streamChat(primary, primaryKey, messages, systemPrompt)
            .catch { error ->
                if (fallback != null && fallback.id != primary.id) {
                    emit("\n[Fallback → ${fallback.name} because: ${error.message}]\n")
                    val fbProvider = providers[fallback.providerType] ?: LocalLiteRtProvider()
                    emitAll(
                        fbProvider.streamChat(
                            fallback,
                            keyStore.getApiKey(fallback.id),
                            messages,
                            systemPrompt
                        )
                    )
                } else {
                    throw error
                }
            }
            .collect { emit(it) }
    }

    private fun AiModelEntity.toDomain() = AiModelConfig(
        id = id,
        name = name,
        providerType = runCatching { AiProviderType.valueOf(providerType) }.getOrDefault(AiProviderType.OPENAI_COMPATIBLE),
        baseUrl = baseUrl,
        modelId = modelId,
        temperature = temperature,
        maxTokens = maxTokens,
        isLocal = isLocal,
        localFilePath = localFilePath,
        isEnabled = isEnabled,
        isFallback = isFallback
    )

    private fun AiModelConfig.toEntity() = AiModelEntity(
        id = id,
        name = name,
        providerType = providerType.name,
        baseUrl = baseUrl,
        modelId = modelId,
        temperature = temperature,
        maxTokens = maxTokens,
        isLocal = isLocal,
        localFilePath = localFilePath,
        isEnabled = isEnabled,
        isFallback = isFallback
    )
}
