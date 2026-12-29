# Nayak AI – Personal Voice Assistant (Android)

Native Android Personal AI Voice Assistant built with **Kotlin**, **Jetpack Compose + Material 3**, **MVVM + Clean Architecture**, **Room**, **DataStore**, **Retrofit/OkHttp**, **Android Keystore**, and a pluggable **Multi-Provider AI Engine**.

## Architecture

- `domain/model/Models.kt` – Core domain models (`AiModelConfig`, `AiProviderType`, `ChatMessage`, `MemoryItem`, `ActivityLog`, `PendingConfirmation`).
- `data/security/SecureKeyStore.kt` – Android Keystore (`AES256_GCM`) encrypted storage for API keys and optional PIN.
- `data/local/NayakDatabase.kt` – Room database (`ai_models`, `chat_messages`, `memories`, `activity_logs`).
- `data/local/AppPreferences.kt` – DataStore preferences for theme, wake word, language, offline mode, and active model.
- `data/ai/` – Pluggable `AiProvider` interface with:
  - `OpenAiCompatibleProvider` (SSE streaming, OpenRouter/Groq/Ollama/Custom REST)
  - `GeminiProvider` (Google Gemini REST API)
  - `ClaudeProvider` (Anthropic Messages API)
  - `LocalLiteRtProvider` (LiteRT-LM / local offline fallback adapter)
  - `AiModelManager` (dynamic switching without restart, health checks, automatic fallback)
- `phone/PhoneControlEngine.kt` – Hindi / English / Hinglish command parser using Android-supported APIs & intents.
- `service/` – Transparent `VoiceAssistantService` (Foreground Service with Emergency Stop), user-authorized `NayakAccessibilityService`, and `NayakNotificationListener`.
- `voice/VoiceEngine.kt` – Android `SpeechRecognizer` + `TextToSpeech` wrapper.
- `ui/` – Futuristic Black + Red + White Material 3 Jetpack Compose UI with animated pulsing microphone, chat, phone control center, custom model manager, API config, memory manager, security center, activity history, and voice settings.

## Build & Run

1. Open `/home/antigravity/NayakAI` in **Android Studio** (or build via Gradle CLI).
2. Sync Gradle (AGP 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01, Compile SDK 35, Min SDK 26).
3. Run on a physical Android device for full microphone, flashlight, camera, and app-launch support.

```bash
cd NayakAI
gradle assembleDebug
```

## Permissions & Security Notes

- **Protected Android settings** (Wi-Fi toggle on Android 10+, Bluetooth, Brightness, Lock Screen) open the official system panel/settings screen instead of bypassing OS restrictions.
- **WhatsApp sending** always shows a confirmation dialog (`PendingConfirmation`) and opens a supported draft intent so the user completes sending.
- **AccessibilityService** (`Nayak AI Assist`) is opt-in and used only for user-authorized actions like Screenshots and Recent Apps.
- **API Keys** are encrypted locally via Android Keystore (`EncryptedSharedPreferences`) and never logged or sent to any third-party backend.

## Features Requiring Additional Runtime / Hardware Support

- **On-device LiteRT-LM / GGUF inference**: `LocalLiteRtProvider` includes the pluggable adapter and offline fallback. Drop in your `.task` / `.litertlm` runtime AAR and model file to execute local weights on-device.
- **Wake word ("Hey Nayak")**: Background foreground service with persistent mic indicator is provided. Integrate a dedicated low-power KWS engine (e.g., Porcupine/OpenWakeWord) for always-on hotword detection.
- **Whisper ASR**: Replace or augment `VoiceEngine` with a local Whisper GGML/ONNX runtime for offline multilingual transcription.
