package com.nayak.ai.core.ai

import com.nayak.ai.domain.model.AiModelConfig

enum class TaskComplexity {
    SIMPLE,
    MODERATE,
    COMPLEX
}

data class RoutingDecision(
    val selectedModel: AiModelConfig?,
    val reason: String,
    val isOffline: Boolean,
    val complexity: TaskComplexity
)

/**
 * Intelligent Hybrid AI Router: picks online vs. offline model based on
 * network availability, user offline preference, and task complexity.
 */
class HybridAiRouter {

    fun classifyComplexity(prompt: String): TaskComplexity {
        val len = prompt.length
        val lower = prompt.lowercase()
        val complexKeywords = listOf(
            "architect", "refactor", "debug", "analyze", "compare", "essay",
            "kotlin", "python", "algorithm", "plan", "summarize document"
        )
        return when {
            len > 180 || complexKeywords.any { lower.contains(it) } -> TaskComplexity.COMPLEX
            len > 60 -> TaskComplexity.MODERATE
            else -> TaskComplexity.SIMPLE
        }
    }

    fun selectModel(
        prompt: String,
        models: List<AiModelConfig>,
        preferredModelId: String?,
        isOnline: Boolean,
        forceOffline: Boolean
    ): RoutingDecision {
        val complexity = classifyComplexity(prompt)
        val localModels = models.filter { it.isLocal && it.isEnabled }
        val onlineModels = models.filter { !it.isLocal && it.isEnabled }

        if (forceOffline || !isOnline) {
            val local = localModels.firstOrNull { it.id == preferredModelId } ?: localModels.firstOrNull()
            return RoutingDecision(
                selectedModel = local,
                reason = if (forceOffline) "Offline mode enabled by user" else "No internet connection",
                isOffline = true,
                complexity = complexity
            )
        }

        val preferred = models.firstOrNull { it.id == preferredModelId && it.isEnabled }
        if (preferred != null) {
            return RoutingDecision(
                selectedModel = preferred,
                reason = "User-selected active model (${preferred.name})",
                isOffline = preferred.isLocal,
                complexity = complexity
            )
        }

        return when (complexity) {
            TaskComplexity.COMPLEX, TaskComplexity.MODERATE -> {
                val chosen = onlineModels.firstOrNull() ?: localModels.firstOrNull()
                RoutingDecision(
                    selectedModel = chosen,
                    reason = "Routed ${complexity.name.lowercase()} task to ${chosen?.name ?: "none"}",
                    isOffline = chosen?.isLocal ?: true,
                    complexity = complexity
                )
            }
            TaskComplexity.SIMPLE -> {
                val chosen = localModels.firstOrNull() ?: onlineModels.firstOrNull()
                RoutingDecision(
                    selectedModel = chosen,
                    reason = "Fast path for simple task",
                    isOffline = chosen?.isLocal ?: true,
                    complexity = complexity
                )
            }
        }
    }
}
