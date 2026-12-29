package com.nayak.ai

import com.nayak.ai.domain.model.AiProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NayakCoreTest {

    @Test
    fun providerTypes_haveExpectedDefaults() {
        assertEquals("https://openrouter.ai/api/v1", AiProviderType.OPENAI_COMPATIBLE.defaultBaseUrl)
        assertTrue(AiProviderType.GEMINI.defaultBaseUrl.contains("googleapis.com"))
        assertTrue(AiProviderType.CLAUDE.defaultBaseUrl.contains("anthropic.com"))
    }
}
