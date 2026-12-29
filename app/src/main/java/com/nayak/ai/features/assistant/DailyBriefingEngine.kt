package com.nayak.ai.features.assistant

import java.util.Calendar

class DailyBriefingEngine {

    fun generateBriefing(
        batteryStatus: String,
        activeModelName: String,
        memoryCount: Int,
        recentActivityCount: Int,
        languageTag: String = "hi-IN"
    ): String {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = when {
            hour < 12 -> if (languageTag.startsWith("hi")) "Good morning!" else "Good morning!"
            hour < 17 -> "Good afternoon!"
            else -> "Good evening!"
        }
        return if (languageTag.startsWith("hi")) {
            "$greeting Main Nayak AI hoon. $batteryStatus Active AI model: $activeModelName. " +
                "Aapke paas $memoryCount saved memories aur $recentActivityCount recent activities hain. " +
                "Aaj kya help karun?"
        } else {
            "$greeting I am Nayak AI. $batteryStatus Active AI model: $activeModelName. " +
                "You have $memoryCount saved memories and $recentActivityCount recent activities. " +
                "How can I help today?"
        }
    }
}
