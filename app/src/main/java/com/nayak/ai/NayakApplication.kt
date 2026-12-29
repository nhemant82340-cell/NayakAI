package com.nayak.ai

import android.app.Application
import com.nayak.ai.data.ai.AiModelManager
import com.nayak.ai.data.local.AppPreferences
import com.nayak.ai.data.local.NayakDatabase
import com.nayak.ai.data.security.SecureKeyStore
import com.nayak.ai.phone.PhoneControlEngine

class NayakApplication : Application() {
    lateinit var database: NayakDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var keyStore: SecureKeyStore
        private set
    lateinit var aiModelManager: AiModelManager
        private set
    lateinit var phoneControlEngine: PhoneControlEngine
        private set

    override fun onCreate() {
        super.onCreate()
        database = NayakDatabase.getInstance(this)
        preferences = AppPreferences(this)
        keyStore = SecureKeyStore(this)
        aiModelManager = AiModelManager(database.aiModelDao(), keyStore)
        phoneControlEngine = PhoneControlEngine(this)
    }
}
