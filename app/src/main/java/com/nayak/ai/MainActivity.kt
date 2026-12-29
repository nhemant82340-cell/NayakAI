package com.nayak.ai

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.nayak.ai.ui.MainViewModel
import com.nayak.ai.ui.NayakApp
import com.nayak.ai.ui.theme.NayakTheme
import com.nayak.ai.voice.VoiceEngine

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels {
        MainViewModel.Factory(application as NayakApplication)
    }
    private lateinit var voiceEngine: VoiceEngine

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions handled gracefully at runtime */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        voiceEngine = VoiceEngine(
            context = this,
            onResult = { spokenText ->
                vm.handleUserCommand(spokenText) { reply ->
                    voiceEngine.speak(reply)
                }
            },
            onStateChange = { listening ->
                vm.setListening(listening)
            }
        )

        setContent {
            val darkMode by vm.darkMode.collectAsState()
            NayakTheme(darkTheme = darkMode) {
                NayakApp(
                    vm = vm,
                    onMicToggle = {
                        if (vm.isListening.value) {
                            voiceEngine.stopListening()
                        } else {
                            requestCorePermissions()
                            voiceEngine.startListening(vm.language.value)
                        }
                    },
                    onRequestPermissions = { requestCorePermissions() }
                )
            }
        }
    }

    private fun requestCorePermissions() {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    override fun onDestroy() {
        super.onDestroy()
        voiceEngine.release()
    }
}
