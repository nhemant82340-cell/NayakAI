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

class GeminiProvider(private val client: OkHttpClient) : AiProvider {

    override suspend fun healthCheck(config: AiModelConfig, apiKey: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = config.baseUrl.ifBlank { "https://generativelanguage.googleapis.com/v1beta" }.trimEnd('/')
                val url = "$base/models/${config.modelId}?key=$apiKey"
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code}: ${res.message}")
                    "Gemini Ready: ${config.modelId}"
                }
            }
        }

    override fun streamChat(
        config: AiModelConfig,
        apiKey: String,
        messages: List<ChatMessage>,
        systemPrompt: String
    ): Flow<String> = flow {
        val base = config.baseUrl.ifBlank { "https://generativelanguage.googleapis.com/v1beta" }.trimEnd('/')
        val url = "$base/models/${config.modelId}:generateContent?key=$apiKey"

        val contents = JSONArray()
        messages.forEach { m ->
            val role = if (m.role == "assistant") "model" else "user"
            contents.put(
                JSONObject()
                    .put("role", role)
                    .put("parts", JSONArray().put(JSONObject().put("text", m.content)))
            )
        }

        val bodyJson = JSONObject()
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", config.temperature)
                    .put("maxOutputTokens", config.maxTokens)
            )

        if (systemPrompt.isNotBlank()) {
            bodyJson.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException("Gemini Error ${response.code}: $raw")
            val obj = JSONObject(raw)
            val text = obj.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text", "")
                .orEmpty()
            emit(text.ifBlank { "(No response)" })
        }
    }.flowOn(Dispatchers.IO)
}
