package com.nayak.ai.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nayak.ai.NayakApplication
import com.nayak.ai.data.local.ActivityLogEntity
import com.nayak.ai.data.local.ChatMessageEntity
import com.nayak.ai.data.local.MemoryEntity
import com.nayak.ai.domain.model.AiModelConfig
import com.nayak.ai.domain.model.AiProviderType
import com.nayak.ai.domain.model.ChatMessage
import com.nayak.ai.domain.model.PendingConfirmation
import com.nayak.ai.phone.CommandResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class MainViewModel(private val app: NayakApplication) : ViewModel() {

    val models: StateFlow<List<AiModelConfig>> = app.aiModelManager.models
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<ChatMessage>> = app.database.chatDao().observeAll()
        .map { list -> list.map { ChatMessage(it.id, it.role, it.content, it.modelName, it.timestamp) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories = app.database.memoryDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activityLogs = app.database.activityLogDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeModelId = app.preferences.activeModelId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val darkMode = app.preferences.darkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val wakeWord = app.preferences.wakeWord
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "Hey Nayak")

    val wakeWordEnabled = app.preferences.wakeWordEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val offlineMode = app.preferences.offlineMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val language = app.preferences.language
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "hi-IN")

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply

    private val _statusBanner = MutableStateFlow("Ready — \"Hey Nayak\" bolein ya mic tap karein")
    val statusBanner: StateFlow<String> = _statusBanner

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation

    init {
        viewModelScope.launch {
            val existing = app.aiModelManager.models.first()
            if (existing.isEmpty()) {
                val defaultLocal = AiModelConfig(
                    id = "local-offline-default",
                    name = "Offline LiteRT-LM (Fallback)",
                    providerType = AiProviderType.LITERT_LM,
                    baseUrl = "local://litert",
                    modelId = "gemma-local",
                    isLocal = true,
                    isFallback = true
                )
                app.aiModelManager.saveModel(defaultLocal, null)
                app.preferences.setActiveModelId(defaultLocal.id)
            }
        }
    }

    fun setListening(active: Boolean) {
        _isListening.value = active
        if (active) _statusBanner.value = "Sun raha hoon..."
    }

    fun clearPendingConfirmation() {
        _pendingConfirmation.value = null
    }

    fun handleUserCommand(input: String, onSpeak: (String) -> Unit = {}) {
        if (input.isBlank()) return
        viewModelScope.launch {
            app.database.chatDao().insert(
                ChatMessageEntity(role = "user", content = input, timestamp = System.currentTimeMillis(), modelName = "")
            )

            // 1. Check local phone control commands first (works offline too!)
            when (val result = app.phoneControlEngine.parseAndExecute(input)) {
                is CommandResult.Executed -> {
                    logActivity("VOICE_CMD", input, "SUCCESS")
                    app.database.chatDao().insert(
                        ChatMessageEntity(role = "assistant", content = result.message, modelName = "Phone Control", timestamp = System.currentTimeMillis())
                    )
                    _statusBanner.value = result.message
                    onSpeak(result.message)
                    return@launch
                }
                is CommandResult.NeedsConfirmation -> {
                    _pendingConfirmation.value = PendingConfirmation(
                        title = result.title,
                        message = "Kya main yeh action proceed karun?",
                        recipient = result.recipient,
                        body = result.body,
                        onConfirm = {
                            val outcome = result.action()
                            viewModelScope.launch {
                                logActivity("CONFIRMED_ACTION", "${result.recipient}: ${result.body}", "SUCCESS")
                                app.database.chatDao().insert(
                                    ChatMessageEntity(role = "assistant", content = outcome, modelName = "Agent", timestamp = System.currentTimeMillis())
                                )
                            }
                            _statusBanner.value = outcome
                            onSpeak(outcome)
                        }
                    )
                    return@launch
                }
                CommandResult.NotMatched -> Unit
            }

            // 2. Fall through to active AI model with streaming + fallback
            val allModels = models.value
            val active = allModels.firstOrNull { it.id == activeModelId.value } ?: allModels.firstOrNull()
            val fallback = allModels.firstOrNull { it.isFallback }

            if (active == null) {
                _statusBanner.value = "Koi AI model configured nahi hai."
                return@launch
            }

            _isThinking.value = true
            _streamingReply.value = ""
            val history = messages.value.takeLast(12)
            val memContext = memories.value.take(5).joinToString("; ") { "${it.key}: ${it.value}" }
            val systemPrompt = buildString {
                append("You are Nayak AI, a helpful personal voice assistant fluent in Hindi, English, and Hinglish. Keep replies concise.")
                if (memContext.isNotBlank()) append(" User memory: $memContext")
            }

            val builder = StringBuilder()
            runCatching {
                app.aiModelManager.streamWithFallback(active, fallback, history, systemPrompt).collect { chunk ->
                    builder.append(chunk)
                    _streamingReply.value = builder.toString()
                }
            }.onFailure { err ->
                builder.append("Error: ${err.message}")
                logActivity("AI_ERROR", err.message.orEmpty(), "ERROR")
            }

            val finalText = builder.toString().ifBlank { "No response received." }
            app.database.chatDao().insert(
                ChatMessageEntity(role = "assistant", content = finalText, modelName = active.name, timestamp = System.currentTimeMillis())
            )
            _streamingReply.value = ""
            _isThinking.value = false
            _statusBanner.value = "Ready"
            onSpeak(finalText.take(220))
        }
    }

    fun saveCustomModel(
        name: String,
        provider: AiProviderType,
        baseUrl: String,
        modelId: String,
        apiKey: String,
        temperature: Float,
        maxTokens: Int,
        isFallback: Boolean
    ) {
        viewModelScope.launch {
            val id = UUID.randomUUID().toString()
            val cleanBaseUrl = baseUrl.trim().ifBlank { provider.defaultBaseUrl }.trimEnd('/')
            val cleanModelId = modelId.trim()
            val cleanApiKey = apiKey.trim()
            val config = AiModelConfig(
                id = id,
                name = name.trim().ifBlank { cleanModelId },
                providerType = provider,
                baseUrl = cleanBaseUrl,
                modelId = cleanModelId,
                temperature = temperature,
                maxTokens = maxTokens,
                isLocal = provider == AiProviderType.LITERT_LM || provider == AiProviderType.LOCAL_LLM,
                isFallback = isFallback
            )
            app.aiModelManager.saveModel(config, cleanApiKey)
            app.preferences.setActiveModelId(id)
            logActivity("MODEL_ADDED", "${config.name} (${config.providerType.displayName})", "SUCCESS")
            _statusBanner.value = "Model added: ${config.name}"
        }
    }

    fun selectActiveModel(id: String) {
        viewModelScope.launch { app.preferences.setActiveModelId(id) }
    }

    fun deleteModel(id: String) {
        viewModelScope.launch { app.aiModelManager.deleteModel(id) }
    }

    fun testModel(config: AiModelConfig) {
        viewModelScope.launch {
            _statusBanner.value = "Testing ${config.name}..."
            val res = app.aiModelManager.testConnection(config)
            _statusBanner.value = res.getOrElse { "Health check failed: ${it.message}" }
        }
    }

    fun addMemory(key: String, value: String) {
        viewModelScope.launch {
            app.database.memoryDao().upsert(
                MemoryEntity(key = key, value = value, category = "User", updatedAt = System.currentTimeMillis())
            )
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { app.database.memoryDao().deleteById(id) }
    }

    fun clearChat() {
        viewModelScope.launch { app.database.chatDao().clearAll() }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { app.preferences.setDarkMode(enabled) }
    }

    fun setWakeWord(word: String, enabled: Boolean) {
        viewModelScope.launch {
            app.preferences.setWakeWord(word)
            app.preferences.setWakeWordEnabled(enabled)
        }
    }

    fun setOfflineMode(enabled: Boolean) {
        viewModelScope.launch { app.preferences.setOfflineMode(enabled) }
    }

    fun setLanguage(lang: String) {
        viewModelScope.launch { app.preferences.setLanguage(lang) }
    }

    private suspend fun logActivity(action: String, detail: String, status: String) {
        app.database.activityLogDao().insert(
            ActivityLogEntity(action = action, detail = detail, status = status, timestamp = System.currentTimeMillis())
        )
    }

    class Factory(private val app: NayakApplication) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(app) as T
    }
}
