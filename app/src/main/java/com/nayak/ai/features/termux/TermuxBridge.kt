package com.nayak.ai.features.termux

import android.content.Context
import android.content.Intent

/**
 * Authorized Termux integration using supported Android intents.
 * Does NOT execute silent commands without user authorization and Termux RUN_COMMAND permission.
 */
class TermuxBridge(private val context: Context) {

    companion object {
        const val TERMUX_PACKAGE = "com.termux"
        const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
        const val EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
        const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
        const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
        const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
    }

    fun isTermuxInstalled(): Boolean {
        return context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE) != null
    }

    fun openTermux(): Result<String> = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(TERMUX_PACKAGE)
            ?: error("Termux is not installed on this device.")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        "Termux khol diya hai."
    }

    /**
     * Hands off an explicitly user-approved command to Termux.
     * Requires the user to grant Termux's RUN_COMMAND permission in app settings.
     */
    fun runUserApprovedCommand(
        commandPath: String,
        arguments: Array<String> = emptyArray(),
        workDir: String = "/data/data/com.termux/files/home",
        inBackground: Boolean = false
    ): Result<String> = runCatching {
        if (!isTermuxInstalled()) error("Termux is not installed.")
        val intent = Intent(ACTION_RUN_COMMAND).apply {
            setClassName(TERMUX_PACKAGE, "com.termux.app.RunCommandService")
            putExtra(EXTRA_COMMAND_PATH, commandPath)
            putExtra(EXTRA_ARGUMENTS, arguments)
            putExtra(EXTRA_WORKDIR, workDir)
            putExtra(EXTRA_BACKGROUND, inBackground)
        }
        context.startService(intent)
        "Command Termux ko handoff kar diya gaya hai (authorized)."
    }
}
