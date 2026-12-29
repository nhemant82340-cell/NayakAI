package com.nayak.ai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nayak.ai.terminal.*
import com.nayak.ai.ui.theme.NayakRed
import kotlinx.coroutines.launch
import java.io.File

private val TermBg = Color(0xFF050507)
private val TermGreen = Color(0xFF22C55E)
private val TermRed = Color(0xFFFF4D4F)
private val TermCyan = Color(0xFF38BDF8)
private val TermGray = Color(0xFF9CA3AF)

@Composable
fun TerminalScreen(
    onVoicePrompt: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workspaceDir = remember { File(context.filesDir, "workspace").apply { mkdirs() } }
    val engine = remember { TerminalEngine(workspaceDir) }
    val agent = remember { AiTerminalAgent(engine) }
    val fileManager = remember { WorkspaceFileManager(workspaceDir) }

    var sessions by remember {
        mutableStateOf(
            listOf(
                TerminalSessionState(
                    title = "Session 1",
                    workingDir = workspaceDir.absolutePath,
                    lines = listOf(
                        TerminalLine(
                            text = "NAYAK PERSONAL TERMINAL • Shell: ${engine.detectShell()}",
                            type = TerminalLineType.SYSTEM
                        ),
                        TerminalLine(
                            text = if (engine.isTermuxAvailable())
                                "Termux bash detected. Python/Node/Git runtimes available if installed."
                            else
                                "Running restricted Android sh sandbox. Install Termux tools for Python/Node/Git.",
                            type = TerminalLineType.SYSTEM
                        )
                    )
                )
            )
        )
    }
    var activeSessionIdx by remember { mutableIntStateOf(0) }
    var commandInput by remember { mutableStateOf("") }
    var pendingCmd by remember { mutableStateOf<PendingTerminalCommand?>(null) }
    var showFilesTab by remember { mutableStateOf(false) }

    val activeSession = sessions.getOrNull(activeSessionIdx) ?: sessions.first()
    val suggestions = remember(commandInput) { engine.autocomplete(commandInput) }

    fun appendLine(sessionId: String, line: TerminalLine) {
        sessions = sessions.map { s ->
            if (s.id == sessionId) s.copy(lines = s.lines + line) else s
        }
    }

    fun runCommand(cmd: String) {
        val trimmed = cmd.trim()
        if (trimmed.isEmpty()) return

        if (trimmed == "clear") {
            sessions = sessions.map { s ->
                if (s.id == activeSession.id) s.copy(lines = emptyList()) else s
            }
            commandInput = ""
            return
        }

        val sessionId = activeSession.id
        if (trimmed.startsWith("cd ")) {
            val targetName = trimmed.removePrefix("cd ").trim()
            val nextDir = if (targetName == "~" || targetName.isEmpty()) workspaceDir
            else File(activeSession.workingDir, targetName).canonicalFile
            if (nextDir.exists() && nextDir.isDirectory) {
                sessions = sessions.map { s ->
                    if (s.id == sessionId) s.copy(
                        workingDir = nextDir.absolutePath,
                        lines = s.lines + TerminalLine(text = "$ $trimmed", type = TerminalLineType.COMMAND),
                        history = s.history + trimmed
                    ) else s
                }
            } else {
                appendLine(sessionId, TerminalLine(text = "cd: $targetName: No such directory", type = TerminalLineType.STDERR))
            }
            commandInput = ""
            return
        }

        sessions = sessions.map { s ->
            if (s.id == sessionId) s.copy(
                lines = s.lines + TerminalLine(text = "$ $trimmed", type = TerminalLineType.COMMAND),
                history = s.history + trimmed,
                isRunning = true
            ) else s
        }
        commandInput = ""

        scope.launch {
            val errBuf = StringBuilder()
            engine.execute(sessionId, trimmed, File(activeSession.workingDir), activeSession.env)
                .collect { line ->
                    appendLine(sessionId, line)
                    if (line.type == TerminalLineType.STDERR) errBuf.appendLine(line.text)
                }
            if (errBuf.isNotBlank()) {
                appendLine(
                    sessionId,
                    TerminalLine(
                        text = "AI Diagnosis: ${agent.diagnoseError(errBuf.toString())}",
                        type = TerminalLineType.AI_DIAGNOSIS
                    )
                )
            }
            sessions = sessions.map { s -> if (s.id == sessionId) s.copy(isRunning = false) else s }
        }
    }

    // Confirmation dialog for sensitive/blocked commands
    pendingCmd?.let { p ->
        AlertDialog(
            onDismissRequest = { pendingCmd = null },
            title = {
                Text(
                    when (p.riskLevel) {
                        CommandRiskLevel.BLOCKED -> "Blocked Command"
                        CommandRiskLevel.SENSITIVE -> "Approval Required"
                        CommandRiskLevel.SAFE -> "Run Proposed Command"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Command: ${p.command}", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text("Explanation: ${p.explanation}")
                    Text("Expected Effect: ${p.expectedEffect}")
                }
            },
            confirmButton = {
                if (p.riskLevel != CommandRiskLevel.BLOCKED) {
                    Button(onClick = {
                        val toRun = p.command
                        pendingCmd = null
                        runCommand(toRun)
                    }) { Text("Run") }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCmd = null }) { Text("Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().background(TermBg).padding(8.dp)
    ) {
        // Header + tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "NAYAK TERMINAL",
                color = NayakRed,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.Monospace,
                fontSize = 15.sp
            )
            Row {
                IconButton(onClick = { showFilesTab = !showFilesTab }) {
                    Icon(Icons.Default.Folder, contentDescription = "Files", tint = Color.White)
                }
                IconButton(onClick = {
                    val out = activeSession.lines.joinToString("\n") { it.text }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("terminal", out))
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = Color.White)
                }
                IconButton(onClick = { engine.emergencyStopAll() }) {
                    Icon(Icons.Default.StopCircle, contentDescription = "Emergency Stop", tint = NayakRed)
                }
            }
        }

        // Session tabs
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            sessions.forEachIndexed { idx, s ->
                FilterChip(
                    selected = idx == activeSessionIdx && !showFilesTab,
                    onClick = {
                        showFilesTab = false
                        activeSessionIdx = idx
                    },
                    label = { Text(s.title, fontSize = 12.sp) }
                )
            }
            AssistChip(
                onClick = {
                    val nextNum = sessions.size + 1
                    sessions = sessions + TerminalSessionState(
                        title = "Session $nextNum",
                        workingDir = workspaceDir.absolutePath
                    )
                    activeSessionIdx = sessions.lastIndex
                    showFilesTab = false
                },
                label = { Text("+ Tab") }
            )
        }

        Spacer(Modifier.height(6.dp))

        if (showFilesTab) {
            WorkspaceFilesPanel(fileManager = fileManager, onOpenInTerminal = { path ->
                showFilesTab = false
                commandInput = "cat \"$path\""
            })
            return@Column
        }

        // Live terminal output
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF0B0B0F), RoundedCornerShape(10.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(activeSession.lines) { line ->
                val color = when (line.type) {
                    TerminalLineType.COMMAND -> Color.White
                    TerminalLineType.STDOUT -> TermGreen
                    TerminalLineType.STDERR -> TermRed
                    TerminalLineType.SYSTEM -> TermGray
                    TerminalLineType.AI_DIAGNOSIS -> TermCyan
                }
                Text(
                    text = line.text,
                    color = color,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }
        }

        // Autocomplete & quick extra keys
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("|", "/", "-", "~", "&&", "ls -la", "pwd").plus(suggestions.take(4)).distinct().forEach { key ->
                AssistChip(
                    onClick = {
                        commandInput = if (key.length <= 2) commandInput + key else key
                    },
                    label = { Text(key, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
                )
            }
        }

        // Command input bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onVoicePrompt) {
                Icon(Icons.Default.Mic, contentDescription = "Voice", tint = NayakRed)
            }
            OutlinedTextField(
                value = commandInput,
                onValueChange = { commandInput = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                placeholder = { Text("Command ya Hinglish instruction...", fontSize = 12.sp) },
                textStyle = LocalTextStyle.current.copy(
                    color = TermGreen,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
            )
            Button(
                onClick = {
                    val proposed = agent.proposeCommand(commandInput)
                    if (proposed.riskLevel == CommandRiskLevel.SAFE && proposed.command == commandInput.trim()) {
                        runCommand(proposed.command)
                    } else {
                        pendingCmd = proposed
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NayakRed)
            ) {
                Text("Run")
            }
        }
    }
}

@Composable
private fun WorkspaceFilesPanel(
    fileManager: WorkspaceFileManager,
    onOpenInTerminal: (String) -> Unit
) {
    var files by remember { mutableStateOf(fileManager.listFiles()) }
    var newName by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("New file or folder name") }
            )
            Button(onClick = {
                if (newName.isNotBlank()) {
                    fileManager.createFolder(name = newName.trim())
                    files = fileManager.listFiles()
                    newName = ""
                }
            }) { Text("+Dir") }
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(files) { file ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable {
                        if (!file.isDirectory) onOpenInTerminal(file.name)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${if (file.isDirectory) "[DIR] " else ""}${file.name}",
                            fontFamily = FontFamily.Monospace
                        )
                        IconButton(onClick = {
                            fileManager.delete(file)
                            files = fileManager.listFiles()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = NayakRed)
                        }
                    }
                }
            }
        }
    }
}
