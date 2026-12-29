package com.nayak.ai.terminal

import java.util.UUID

enum class TerminalLineType {
    COMMAND,
    STDOUT,
    STDERR,
    SYSTEM,
    AI_DIAGNOSIS
}

data class TerminalLine(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val type: TerminalLineType,
    val timestamp: Long = System.currentTimeMillis()
)

enum class CommandRiskLevel {
    SAFE,
    SENSITIVE,
    BLOCKED
}

data class PendingTerminalCommand(
    val originalPrompt: String,
    val command: String,
    val explanation: String,
    val expectedEffect: String,
    val riskLevel: CommandRiskLevel
)

data class SshProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    val lastConnected: Long = 0L
)

data class TerminalSessionState(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val workingDir: String,
    val lines: List<TerminalLine> = emptyList(),
    val history: List<String> = emptyList(),
    val env: Map<String, String> = emptyMap(),
    val isRunning: Boolean = false
)
