package com.nayak.ai.phone

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.nayak.ai.service.NayakAccessibilityService
import java.util.Locale

sealed class CommandResult {
    data class Executed(val message: String) : CommandResult()
    data class NeedsConfirmation(
        val title: String,
        val recipient: String,
        val body: String,
        val action: () -> String
    ) : CommandResult()
    object NotMatched : CommandResult()
}

class PhoneControlEngine(private val context: Context) {

    fun parseAndExecute(rawInput: String): CommandResult {
        val text = rawInput.lowercase(Locale.ROOT).trim()
        if (text.isBlank()) return CommandResult.NotMatched

        // Battery
        if (text.contains("battery") || text.contains("charge") || text.contains("बैटरी")) {
            return CommandResult.Executed(getBatteryStatus())
        }

        // Torch / Flashlight
        if (text.contains("torch") || text.contains("flashlight") || text.contains("टॉर्च")) {
            val turnOn = !text.contains("off") && !text.contains("band") && !text.contains("बंद")
            return CommandResult.Executed(setTorch(turnOn))
        }

        // Wi-Fi Settings (Android 10+ requires user panel)
        if (text.contains("wifi") || text.contains("wi-fi") || text.contains("वाईफाई")) {
            openSettings(Settings.Panel.ACTION_WIFI)
            return CommandResult.Executed("Wi-Fi settings panel khol diya hai. Kripya toggle complete karein.")
        }

        // Bluetooth Settings
        if (text.contains("bluetooth") || text.contains("ब्लूटूथ")) {
            openSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            return CommandResult.Executed("Bluetooth settings khol di hai. Kripya toggle complete karein.")
        }

        // Volume
        if (text.contains("volume") || text.contains("awaaz") || text.contains("वॉल्यूम")) {
            val num = Regex("""(\d{1,3})""").find(text)?.groupValues?.get(1)?.toIntOrNull()
            return if (num != null) {
                CommandResult.Executed(setVolumePercent(num.coerceIn(0, 100)))
            } else if (text.contains("kam") || text.contains("down") || text.contains("decrease")) {
                CommandResult.Executed(adjustVolume(AudioManager.ADJUST_LOWER))
            } else {
                CommandResult.Executed(adjustVolume(AudioManager.ADJUST_RAISE))
            }
        }

        // Brightness settings (protected system setting)
        if (text.contains("brightness") || text.contains("रोशनी")) {
            openSettings(Settings.ACTION_DISPLAY_SETTINGS)
            return CommandResult.Executed("Display settings khol di hai. Kripya brightness adjust karein.")
        }

        // Camera
        if (text.contains("camera") || text.contains("कैमरा")) {
            return CommandResult.Executed(openCamera())
        }

        // Screenshot (requires Accessibility Service)
        if (text.contains("screenshot") || text.contains("स्क्रीनशॉट")) {
            val ok = NayakAccessibilityService.takeScreenshotIfEnabled()
            return CommandResult.Executed(
                if (ok) "Screenshot liya ja raha hai."
                else "Screenshot ke liye Settings → Security Center mein Nayak AI Assist Accessibility enable karein."
            )
        }

        // Recent apps
        if (text.contains("recent") || text.contains("रिसेंट")) {
            val ok = NayakAccessibilityService.openRecentsIfEnabled()
            return CommandResult.Executed(
                if (ok) "Recent apps khol diye gaye hain."
                else "Recent apps ke liye Nayak AI Assist Accessibility enable karein."
            )
        }

        // App launchers
        if (text.contains("youtube") || text.contains("यूट्यूब")) {
            return CommandResult.Executed(launchApp("com.google.android.youtube", "YouTube"))
        }
        if (text.contains("maps") || text.contains("मैप्स")) {
            return CommandResult.Executed(launchApp("com.google.android.apps.maps", "Google Maps"))
        }
        if (text.contains("settings") || text.contains("सेटिंग")) {
            openSettings(Settings.ACTION_SETTINGS)
            return CommandResult.Executed("Phone settings khol di hai.")
        }

        // WhatsApp message draft with confirmation (never silently sends)
        if (text.contains("whatsapp") && (text.contains("message") || text.contains("bhejo") || text.contains("send"))) {
            val message = rawInput.substringAfter("ki ", "").ifBlank {
                rawInput.substringAfter("message ", "").ifBlank { "Hello" }
            }
            val recipient = Regex("""(?:nayak[,\s]+)?([a-zA-Z]+)\s+ko""").find(text)?.groupValues?.get(1)
                ?.replaceFirstChar { it.uppercase() } ?: "Selected Contact"
            return CommandResult.NeedsConfirmation(
                title = "Confirm WhatsApp Message",
                recipient = recipient,
                body = message,
                action = { openWhatsAppDraft(message) }
            )
        }

        if (text.contains("whatsapp") || text.contains("व्हाट्सएप")) {
            return CommandResult.Executed(launchApp("com.whatsapp", "WhatsApp"))
        }

        // Alarm
        if (text.contains("alarm") || text.contains("अलार्म")) {
            val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return CommandResult.Executed("Alarm screen khol diya hai.")
        }

        // Phone unlock (only via supported Android authentication)
        if (text.contains("unlock")) {
            return CommandResult.Executed("Android security ke kaaran phone sirf aapke Biometric/PIN se hi unlock ho sakta hai.")
        }

        return CommandResult.NotMatched
    }

    fun getBatteryStatus(): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        return if (pct >= 0) "Battery abhi $pct% hai." else "Battery level read nahi ho paya."
    }

    fun setTorch(on: Boolean): String {
        return runCatching {
            val cam = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = cam.cameraIdList.firstOrNull() ?: return "Flashlight available nahi hai."
            cam.setTorchMode(id, on)
            if (on) "Torch on kar diya hai." else "Torch off kar diya hai."
        }.getOrElse { "Torch error: ${it.message}" }
    }

    fun setVolumePercent(percent: Int): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (max * percent) / 100
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
        return "Media volume $percent% set kar diya hai."
    }

    fun adjustVolume(direction: Int): String {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return "Volume adjust kar diya hai."
    }

    fun openCamera(): String {
        return runCatching {
            val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Camera khol diya hai."
        }.getOrElse { "Camera open nahi ho paya: ${it.message}" }
    }

    fun launchApp(packageName: String, label: String): String {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "$label khol diya hai."
        } else {
            "$label is device par installed nahi mila."
        }
    }

    fun openSettings(action: String) {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun openWhatsAppDraft(message: String): String {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            `package` = "com.whatsapp"
            putExtra(Intent.EXTRA_TEXT, message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "WhatsApp draft khol diya hai. Recipient select karke Send tap karein."
        }.getOrElse {
            "WhatsApp open nahi ho paya: ${it.message}"
        }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun openMapsNavigation(query: String): String {
        val uri = Uri.parse("google.navigation:q=${Uri.encode(query)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "Google Maps navigation start kar diya: $query"
        }.getOrElse { "Google Maps open nahi ho paya." }
    }
}
