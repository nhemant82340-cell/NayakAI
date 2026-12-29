package com.nayak.ai.terminal

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.ConcurrentHashMap

/**
 * Real Android user-space shell backend using ProcessBuilder inside the app sandbox.
 * Runs strictly as the restricted app UID (no root, no SELinux/sandbox bypass).
 */
class TerminalEngine(private val baseWorkspaceDir: File) {

    private val activeProcesses = ConcurrentHashMap<String, Process>()

    init {
        if (!baseWorkspaceDir.exists()) {
            baseWorkspaceDir.mkdirs()
        }
    }

    fun getDefaultWorkspace(): File = baseWorkspaceDir

    fun detectShell(): String {
        val candidates = listOf(
            "/data/data/com.termux/files/usr/bin/bash",
            "/system/bin/sh"
        )
        return candidates.firstOrNull { File(it).canExecute() } ?: "/system/bin/sh"
    }

    fun isTermuxAvailable(): Boolean = File("/data/data/com.termux/files/usr/bin/bash").canExecute()

    fun classifyCommand(command: String): CommandRiskLevel {
        val lower = command.trim().lowercase()
        val blockedPatterns = listOf(
            "su ", "su\n", "sudo ", "chmod 777 /", "rm -rf /", "dd if=", "mkfs", ":(){ :|:& };:"
        )
        if (blockedPatterns.any { lower.contains(it) } || lower == "su") {
            return CommandRiskLevel.BLOCKED
        }

        val sensitivePatterns = listOf(
            "rm ", "rm -", "mv ", "pkg install", "apt install", "pip install",
            "npm install", "curl ", "wget ", "ssh ", "scp ", "sftp ", "git push", "kill "
        )
        if (sensitivePatterns.any { lower.contains(it) }) {
            return CommandRiskLevel.SENSITIVE
        }

        return CommandRiskLevel.SAFE
    }

    fun autocomplete(prefix: String): List<String> {
        val builtIns = listOf(
            "ls", "ls -la", "pwd", "cd", "mkdir", "touch", "cat", "echo", "clear",
            "cp", "mv", "rm", "grep", "find", "chmod", "whoami", "uname -a", "env",
            "export", "date", "ps", "df -h", "free -m", "python3", "node", "git",
            "git status", "git init", "git add .", "git commit -m", "curl", "wget",
            "sqlite3", "php", "ssh", "exit"
        )
        if (prefix.isBlank()) return builtIns.take(8)
        return builtIns.filter { it.startsWith(prefix.trim(), ignoreCase = true) }.take(8)
    }

    /**
     * Executes a shell command in the given session and streams stdout/stderr live.
     */
    fun execute(
        sessionId: String,
        command: String,
        workingDir: File,
        extraEnv: Map<String, String> = emptyMap()
    ): Flow<TerminalLine> = flow {
        val shell = detectShell()
        val envMap = mutableMapOf<String, String>()
        envMap["HOME"] = baseWorkspaceDir.absolutePath
        envMap["PWD"] = workingDir.absolutePath
        envMap.putAll(extraEnv)

        val pb = ProcessBuilder(shell, "-c", command)
            .directory(if (workingDir.exists()) workingDir else baseWorkspaceDir)
        pb.environment().putAll(envMap)

        val process = pb.start()
        activeProcesses[sessionId] = process

        try {
            val stdOutReader = BufferedReader(InputStreamReader(process.inputStream))
            val stdErrReader = BufferedReader(InputStreamReader(process.errorStream))

            var line: String?
            while (stdOutReader.readLine().also { line = it } != null) {
                emit(TerminalLine(text = line.orEmpty(), type = TerminalLineType.STDOUT))
            }
            while (stdErrReader.readLine().also { line = it } != null) {
                emit(TerminalLine(text = line.orEmpty(), type = TerminalLineType.STDERR))
            }

            val exitCode = process.waitFor()
            if (exitCode != 0) {
                emit(
                    TerminalLine(
                        text = "[Process exited with code $exitCode]",
                        type = TerminalLineType.STDERR
                    )
                )
            }
        } finally {
            activeProcesses.remove(sessionId)
            process.destroy()
        }
    }.flowOn(Dispatchers.IO)

    fun stopSessionProcess(sessionId: String): Boolean {
        val proc = activeProcesses.remove(sessionId) ?: return false
        proc.destroyForcibly()
        return true
    }

    fun emergencyStopAll() {
        activeProcesses.values.forEach { it.destroyForcibly() }
        activeProcesses.clear()
    }
}
