package com.nayak.ai.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nayak.ai.domain.model.AiProviderType
import com.nayak.ai.service.NayakAccessibilityService
import com.nayak.ai.service.VoiceAssistantService
import com.nayak.ai.ui.theme.NayakRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NayakApp(
    vm: MainViewModel,
    onMicToggle: () -> Unit,
    onRequestPermissions: () -> Unit
) {
    val navController = rememberNavController()
    val pending by vm.pendingConfirmation.collectAsState()

    // Sensitive Action Confirmation Dialog
    pending?.let { conf ->
        AlertDialog(
            onDismissRequest = { vm.clearPendingConfirmation() },
            title = { Text(conf.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(conf.message)
                    conf.recipient?.let { Text("To: $it", fontWeight = FontWeight.Bold) }
                    conf.body?.let { Text("Message: $it") }
                }
            },
            confirmButton = {
                Button(onClick = {
                    conf.onConfirm()
                    vm.clearPendingConfirmation()
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { vm.clearPendingConfirmation() }) { Text("Cancel") }
            }
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: "home"
    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentRoute == "home",
                    onClick = { navigateTab("home") },
                    icon = { Icon(Icons.Default.Mic, contentDescription = "Voice") },
                    label = { Text("Voice") }
                )
                NavigationBarItem(
                    selected = currentRoute == "chat",
                    onClick = { navigateTab("chat") },
                    icon = { Icon(Icons.Default.Chat, contentDescription = "Chat") },
                    label = { Text("Chat") }
                )
                NavigationBarItem(
                    selected = currentRoute == "control",
                    onClick = { navigateTab("control") },
                    icon = { Icon(Icons.Default.PhoneAndroid, contentDescription = "Control") },
                    label = { Text("Control") }
                )
                NavigationBarItem(
                    selected = currentRoute == "models" || currentRoute == "api_config",
                    onClick = { navigateTab("models") },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Models") },
                    label = { Text("Models") }
                )
                NavigationBarItem(
                    selected = currentRoute in setOf("menu", "memory", "history", "security", "voice_settings", "terminal"),
                    onClick = { navigateTab("menu") },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "More") },
                    label = { Text("More") }
                )
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding)
        ) {
            composable("home") {
                HomeVoiceScreen(vm = vm, onMicToggle = onMicToggle)
            }
            composable("chat") { ChatScreen(vm) }
            composable("control") { PhoneControlScreen(vm) }
            composable("models") {
                CustomModelsScreen(vm, onAddClick = { navController.navigate("api_config") })
            }
            composable("api_config") {
                ApiConfigScreen(vm, onDone = { navController.popBackStack() })
            }
            composable("menu") {
                MoreMenuScreen(
                    vm = vm,
                    onNavigate = { navController.navigate(it) },
                    onRequestPermissions = onRequestPermissions
                )
            }
            composable("memory") { MemoryScreen(vm) }
            composable("history") { HistoryScreen(vm) }
            composable("security") { SecurityScreen() }
            composable("voice_settings") { VoiceSettingsScreen(vm) }
            composable("terminal") { TerminalScreen(onVoicePrompt = onMicToggle) }
        }
    }
}

@Composable
fun HomeVoiceScreen(vm: MainViewModel, onMicToggle: () -> Unit) {
    val isListening by vm.isListening.collectAsState()
    val isThinking by vm.isThinking.collectAsState()
    val banner by vm.statusBanner.collectAsState()
    val streaming by vm.streamingReply.collectAsState()
    val models by vm.models.collectAsState()
    val activeId by vm.activeModelId.collectAsState()
    val activeName = models.firstOrNull { it.id == activeId }?.name ?: "Offline Fallback"

    val pulse = rememberInfiniteTransition(label = "micPulse")
    val scale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening || isThinking) 1.18f else 1.03f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "scale"
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("NAYAK AI", fontSize = 26.sp, fontWeight = FontWeight.Black, color = NayakRed)
            Spacer(Modifier.height(4.dp))
            AssistChip(onClick = {}, label = { Text(activeName) })
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(160.dp)
                    .scale(scale)
                    .clip(CircleShape)
                    .background(if (isListening) NayakRed else NayakRed.copy(alpha = 0.25f))
                    .clickable { onMicToggle() },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(NayakRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.GraphicEq else Icons.Default.Mic,
                        contentDescription = "Microphone",
                        tint = Color.White,
                        modifier = Modifier.size(54.dp)
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(banner, style = MaterialTheme.typography.bodyLarge)
            if (streaming.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(streaming, modifier = Modifier.padding(14.dp))
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { vm.handleUserCommand("Battery kitni hai?") }) { Text("Battery") }
            OutlinedButton(onClick = { vm.handleUserCommand("Torch on karo") }) { Text("Torch") }
            OutlinedButton(onClick = { vm.handleUserCommand("Camera kholo") }) { Text("Camera") }
        }
    }
}

@Composable
fun ChatScreen(vm: MainViewModel) {
    val messages by vm.messages.collectAsState()
    val streaming by vm.streamingReply.collectAsState()
    var input by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("AI Chat", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = { vm.clearChat() }) { Text("Clear") }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(messages) { msg ->
                val isUser = msg.role == "user"
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUser) NayakRed else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(msg.content, color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface)
                            if (msg.modelName.isNotBlank()) {
                                Text(msg.modelName, fontSize = 10.sp, color = Color.Gray)
                            }
                        }
                    }
                }
            }
            if (streaming.isNotBlank()) {
                item {
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Text(streaming, modifier = Modifier.padding(12.dp))
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Hindi, English ya Hinglish mein likhein...") }
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = {
                vm.handleUserCommand(input)
                input = ""
            }) { Text("Send") }
        }
    }
}

@Composable
fun PhoneControlScreen(vm: MainViewModel) {
    val actions = listOf(
        "Torch On" to "Torch on karo",
        "Torch Off" to "Torch off karo",
        "Wi-Fi Panel" to "WiFi on karo",
        "Bluetooth Settings" to "Bluetooth on karo",
        "Volume 50%" to "Volume 50% karo",
        "Brightness Settings" to "Brightness kam karo",
        "Battery Status" to "Battery kitni hai?",
        "Open Camera" to "Camera kholo",
        "Open YouTube" to "YouTube kholo",
        "Open WhatsApp" to "WhatsApp kholo",
        "Open Maps" to "Google Maps kholo",
        "Open Alarms" to "Alarm lagao",
        "Screenshot" to "Screenshot lo",
        "Recent Apps" to "Recent apps kholo"
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text("Phone Control Center", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
        }
        items(actions) { (label, cmd) ->
            Card(modifier = Modifier.fillMaxWidth().clickable { vm.handleUserCommand(cmd) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, fontWeight = FontWeight.Medium)
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
fun CustomModelsScreen(vm: MainViewModel, onAddClick: () -> Unit) {
    val models by vm.models.collectAsState()
    val activeId by vm.activeModelId.collectAsState()
    val statusBanner by vm.statusBanner.collectAsState()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Custom AI Models", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Button(onClick = onAddClick) { Text("+ Add") }
        }
        Spacer(Modifier.height(8.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Text(statusBanner, modifier = Modifier.padding(12.dp), fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(models) { m ->
                val isSelected = m.id == activeId
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { vm.selectActiveModel(m.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) NayakRed.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(m.name, fontWeight = FontWeight.Bold)
                        Text("${m.providerType.displayName} • ${m.modelId}", fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { vm.testModel(m) }) { Text("Test") }
                            TextButton(onClick = { vm.selectActiveModel(m.id) }) {
                                Text(if (isSelected) "Active" else "Use")
                            }
                            if (!m.isFallback) {
                                TextButton(onClick = { vm.deleteModel(m.id) }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ApiConfigScreen(vm: MainViewModel, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var provider by remember { mutableStateOf(AiProviderType.OPENAI_COMPATIBLE) }
    var baseUrl by remember { mutableStateOf(provider.defaultBaseUrl) }
    var modelId by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var isFallback by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Add Custom AI Model", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("API Base URL") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = modelId, onValueChange = { modelId = it }, label = { Text("Model ID (e.g. gpt-4o-mini, gemini-2.5-flash)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key (Keystore encrypted)") }, modifier = Modifier.fillMaxWidth())

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(AiProviderType.OPENAI_COMPATIBLE, AiProviderType.GEMINI, AiProviderType.CLAUDE).forEach { p ->
                FilterChip(
                    selected = provider == p,
                    onClick = {
                        provider = p
                        baseUrl = p.defaultBaseUrl
                    },
                    label = { Text(p.displayName.substringBefore(" ")) }
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = isFallback, onCheckedChange = { isFallback = it })
            Text("Use as Fallback Model")
        }

        errorMsg?.let { Text(it, color = NayakRed, fontSize = 13.sp) }

        Button(
            onClick = {
                if (modelId.isBlank()) {
                    errorMsg = "Model ID zaroori hai."
                } else if (apiKey.isBlank()) {
                    errorMsg = "API Key zaroori hai."
                } else {
                    errorMsg = null
                    vm.saveCustomModel(name, provider, baseUrl, modelId, apiKey, 0.7f, 1024, isFallback)
                    onDone()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save Model") }
    }
}

@Composable
fun MoreMenuScreen(
    vm: MainViewModel,
    onNavigate: (String) -> Unit,
    onRequestPermissions: () -> Unit
) {
    val context = LocalContext.current
    val darkMode by vm.darkMode.collectAsState()
    val offline by vm.offlineMode.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { Text("Settings & Centers", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        item {
            Card(modifier = Modifier.fillMaxWidth().clickable { onNavigate("terminal") }) {
                Text("Nayak Personal Terminal (Advanced)", modifier = Modifier.padding(16.dp), fontWeight = FontWeight.Bold, color = NayakRed)
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth().clickable { onNavigate("voice_settings") }) {
                Text("Voice & Wake Word Settings", modifier = Modifier.padding(16.dp))
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth().clickable { onNavigate("memory") }) {
                Text("Memory Manager", modifier = Modifier.padding(16.dp))
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth().clickable { onNavigate("security") }) {
                Text("Security Center & Permissions", modifier = Modifier.padding(16.dp))
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth().clickable { onNavigate("history") }) {
                Text("Activity History", modifier = Modifier.padding(16.dp))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Dark Theme (Black + Red)")
                Switch(checked = darkMode, onCheckedChange = { vm.setDarkMode(it) })
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Offline Mode")
                Switch(checked = offline, onCheckedChange = { vm.setOfflineMode(it) })
            }
        }
        item {
            Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                Text("Request Runtime Permissions")
            }
        }
        item {
            OutlinedButton(
                onClick = { context.stopService(Intent(context, VoiceAssistantService::class.java)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Emergency Stop Voice Service", color = NayakRed)
            }
        }
    }
}

@Composable
fun MemoryScreen(vm: MainViewModel) {
    val memories by vm.memories.collectAsState()
    var key by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Memory Manager", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Preference / Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Value") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            if (key.isNotBlank() && value.isNotBlank()) {
                vm.addMemory(key, value)
                key = ""; value = ""
            }
        }) { Text("Save Memory") }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(memories) { m ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(m.key, fontWeight = FontWeight.Bold)
                            Text(m.value)
                        }
                        TextButton(onClick = { vm.deleteMemory(m.id) }) { Text("Delete") }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(vm: MainViewModel) {
    val logs by vm.activityLogs.collectAsState()
    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Activity History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        items(logs) { log ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("${log.action} • ${log.status}", fontWeight = FontWeight.Bold)
                    Text(log.detail, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
fun SecurityScreen() {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Security & Privacy Center", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("API keys are encrypted with Android Keystore (AES-256-GCM). No hidden recording or security bypasses.")
        Text("Accessibility Status: ${if (NayakAccessibilityService.isEnabled()) "Enabled" else "Disabled"}")
        Button(onClick = {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text("Open Accessibility Settings") }
        OutlinedButton(onClick = {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text("Open Notification Access Settings") }
    }
}

@Composable
fun VoiceSettingsScreen(vm: MainViewModel) {
    val wakeWord by vm.wakeWord.collectAsState()
    val enabled by vm.wakeWordEnabled.collectAsState()
    val lang by vm.language.collectAsState()
    var editWord by remember(wakeWord) { mutableStateOf(wakeWord) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Voice & Wake Word Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = editWord, onValueChange = { editWord = it }, label = { Text("Custom Wake Word") }, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Background Wake Word Service")
            Switch(checked = enabled, onCheckedChange = { vm.setWakeWord(editWord, it) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = lang == "hi-IN", onClick = { vm.setLanguage("hi-IN") }, label = { Text("Hindi / Hinglish") })
            FilterChip(selected = lang == "en-IN", onClick = { vm.setLanguage("en-IN") }, label = { Text("English (India)") })
        }
        Button(onClick = { vm.setWakeWord(editWord, enabled) }) { Text("Save Voice Settings") }
    }
}
