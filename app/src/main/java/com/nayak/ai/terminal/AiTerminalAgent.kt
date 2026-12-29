package com.nayak.ai.terminal

import java.util.Locale

/**
 * Translates natural-language (Hindi/English/Hinglish) instructions into
 * proposed shell commands with explanation, expected effect, and risk level.
 * Never executes commands silently.
 */
class AiTerminalAgent(private val engine: TerminalEngine) {

    fun proposeCommand(naturalInput: String): PendingTerminalCommand {
        val lower = naturalInput.lowercase(Locale.ROOT).trim()

        val (cmd, explanation, effect) = when {
            lower.contains("files") || lower.contains("list") || lower.contains("ls") || lower.contains("dikhao") ->
                Triple("ls -la", "Lists all files and folders in the current workspace.", "Read-only directory listing.")

            lower.contains("where am i") || lower.contains("current folder") || lower.contains("path") ->
                Triple("pwd", "Prints the current working directory path.", "Read-only path output.")

            lower.contains("storage") || lower.contains("disk") || lower.contains("space") ->
                Triple("df -h", "Shows available storage space on mounted partitions.", "Read-only disk usage info.")

            lower.contains("system info") || lower.contains("kernel") || lower.contains("version") ->
                Triple("uname -a", "Displays Android Linux kernel and architecture details.", "Read-only system info.")

            lower.contains("python version") ->
                Triple("python3 --version", "Checks if Python 3 is installed in your environment.", "Read-only version check.")

            lower.contains("node version") ->
                Triple("node --version", "Checks if Node.js is installed in your environment.", "Read-only version check.")

            lower.contains("git status") ->
                Triple("git status", "Shows modified/untracked files in the current Git repository.", "Read-only Git status.")

            lower.contains("folder banao") || lower.contains("create folder") || lower.contains("mkdir") -> {
                val name = lower.substringAfter("folder ", "")
                    .substringAfter("mkdir ", "")
                    .replace("banao", "")
                    .trim()
                    .ifBlank { "new_project" }
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                Triple("mkdir -p $name", "Creates a new directory named '$name'.", "Adds folder '$name' in workspace.")
            }

            else -> Triple(
                naturalInput,
                "Runs the command directly in the restricted user-space shell.",
                "Depends on the command arguments."
            )
        }

        val risk = engine.classifyCommand(cmd)
        return PendingTerminalCommand(
            originalPrompt = naturalInput,
            command = cmd,
            explanation = explanation,
            expectedEffect = effect,
            riskLevel = risk
        )
    }

    fun diagnoseError(stderr: String): String {
        val lower = stderr.lowercase(Locale.ROOT)
        return when {
            lower.contains("not found") || lower.contains("no such file") ->
                "Tool or file not found. Android's built-in /system/bin/sh has limited binaries. Install Termux tools (Python, Node, Git, etc.) or verify the file path with `ls -la`."
            lower.contains("permission denied") ->
                "Permission denied. Nayak Terminal runs inside the restricted Android app sandbox without root. Operate inside the app workspace or use SAF for external files."
            lower.contains("syntax error") ->
                "Shell syntax error. Check quotes, brackets, and spaces in your command."
            else ->
                "Command failed. Check the stderr output above or ask Nayak AI in Chat for a detailed fix."
        }
    }
}
