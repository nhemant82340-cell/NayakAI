package com.nayak.ai.data.ai

import com.nayak.ai.domain.model.AiModelConfig
import com.nayak.ai.domain.model.ChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

class ClaudeProvider(private val client: OkHttpClient) : AiProvider {

    override suspend fun healthCheck(config: AiModelConfig, apiKey: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (apiKey.isBlank()) error("Claude API key is empty")
                "Claude configured: ${config.modelId}"
            }
        }

    override fun streamChat(
        config: AiModelConfig,
        apiKey: String,
        messages: List<ChatMessage>,
        systemPrompt: String
    ): Flow<String> = flow {
        val base = config.baseUrl.ifBlank { "https://api.anthropic.com/v1" }.trimEnd('/')
        val url = "$base/messages"

        val msgArray = JSONArray()
        messages.forEach { m ->
            msgArray.put(JSONObject().put("role", m.role).put("content", m.content))
        }

        val bodyJson = JSONObject()
            .put("model", config.modelId)
            .put("max_tokens", config.maxTokens)
            .put("temperature", config.temperature)
            .put("messages", msgArray)

        if (systemPrompt.isNotBlank()) bodyJson.put("system", systemPrompt)

        val request = Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("anthropic-version", "2023-06-01")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Claude Error ${response.code}: $raw")
            val obj = JSONObject(raw)
            val text = obj.optJSONArray("content")
                ?.optJSONObject(0)
                ?.optString("text", "")
                .orEmpty()
            emit(text.ifBlank { "(No response)" })
        }
    }.flowOn(Dispatchers.IO)
}
