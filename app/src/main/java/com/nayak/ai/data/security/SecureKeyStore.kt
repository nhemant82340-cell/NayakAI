package com.nayak.ai.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SecureKeyStore(context: Context) {
    private val prefs: SharedPreferences

    init {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        prefs = EncryptedSharedPreferences.create(
            context,
            "nayak_secure_keys",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveApiKey(modelConfigId: String, apiKey: String) {
        prefs.edit().putString("api_key_$modelConfigId", apiKey).apply()
    }

    fun getApiKey(modelConfigId: String): String {
        return prefs.getString("api_key_$modelConfigId", "") ?: ""
    }

    fun deleteApiKey(modelConfigId: String) {
        prefs.edit().remove("api_key_$modelConfigId").apply()
    }

    fun savePin(pin: String) {
        prefs.edit().putString("app_security_pin", pin).apply()
    }

    fun verifyPin(pin: String): Boolean {
        val saved = prefs.getString("app_security_pin", null) ?: return true
        return saved == pin
    }

    fun hasPin(): Boolean = !prefs.getString("app_security_pin", null).isNullOrEmpty()
}
