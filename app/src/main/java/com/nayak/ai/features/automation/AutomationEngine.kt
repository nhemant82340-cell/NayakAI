package com.nayak.ai.features.automation

import java.util.UUID

enum class TriggerType {
    TIME,
    BATTERY,
    NETWORK,
    MANUAL_VOICE
}

enum class ActionType {
    SPEAK_MESSAGE,
    CREATE_REMINDER,
    OPEN_APP,
    SWITCH_MODEL,
    DAILY_BRIEFING,
    OPEN_SETTINGS
}

data class AutomationRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val triggerType: TriggerType,
    val triggerValue: String,
    val actionType: ActionType,
    val actionPayload: String,
    val isEnabled: Boolean = true,
    val lastRunAt: Long? = null
)

data class AutomationExecution(
    val id: String = UUID.randomUUID().toString(),
    val ruleId: String,
    val ruleName: String,
    val status: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis()
)

class AutomationEngine {
    private val rules = mutableListOf<AutomationRule>()
    private val logs = mutableListOf<AutomationExecution>()

    fun getRules(): List<AutomationRule> = rules.toList()
    fun getLogs(): List<AutomationExecution> = logs.toList()

    fun addRule(rule: AutomationRule) {
        rules.add(rule)
    }

    fun toggleRule(id: String, enabled: Boolean) {
        val idx = rules.indexOfFirst { it.id == id }
        if (idx >= 0) rules[idx] = rules[idx].copy(isEnabled = enabled)
    }

    fun deleteRule(id: String) {
        rules.removeAll { it.id == id }
    }

    fun logExecution(rule: AutomationRule, status: String, detail: String) {
        logs.add(0, AutomationExecution(ruleId = rule.id, ruleName = rule.name, status = status, detail = detail))
    }
}
