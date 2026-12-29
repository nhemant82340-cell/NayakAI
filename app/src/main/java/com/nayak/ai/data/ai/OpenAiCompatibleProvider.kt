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
import java.io.BufferedReader
import java.io.InputStreamReader

class OpenAiCompatibleProvider(private val client: OkHttpClient) : AiProvider {

    override suspend fun healthCheck(config: AiModelConfig, apiKey: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val base = config.baseUrl.trimEnd('/')
                val url = "$base/models"
                val req = Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer $apiKey")
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code}: ${res.message}")
                    "Connected (${res.code}) to ${config.name}"
                }
            }
        }

    override fun streamChat(
        config: AiModelConfig,
        apiKey: String,
        messages: List<ChatMessage>,
        systemPrompt: String
    ): Flow<String> = flow {
        val base = config.baseUrl.trimEnd('/')
        val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"

        val msgArray = JSONArray()
        if (systemPrompt.isNotBlank()) {
            msgArray.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        messages.forEach { m ->
            msgArray.put(JSONObject().put("role", m.role).put("content", m.content))
        }

        val bodyJson = JSONObject()
            .put("model", config.modelId)
            .put("messages", msgArray)
            .put("temperature", config.temperature)
            .put("max_tokens", config.maxTokens)
            .put("stream", true)

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("API Error ${response.code}: ${response.body?.string().orEmpty()}")
            }
            val source = response.body?.byteStream() ?: throw IllegalStateException("Empty response body")
            BufferedReader(InputStreamReader(source)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (trimmed.startsWith("data:")) {
                        val payload = trimmed.removePrefix("data:").trim()
                        if (payload == "[DONE]") break
                        runCatching {
                            val obj = JSONObject(payload)
                            val delta = obj.getJSONArray("choices")
                                .getJSONObject(0)
                                .optJSONObject("delta")
                                ?.optString("content", "")
                            if (!delta.isNullOrEmpty()) emit(delta)
                        }
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)
}
