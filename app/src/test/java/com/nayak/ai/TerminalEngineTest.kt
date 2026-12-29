package com.nayak.ai

import com.nayak.ai.terminal.AiTerminalAgent
import com.nayak.ai.terminal.CommandRiskLevel
import com.nayak.ai.terminal.TerminalEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TerminalEngineTest {

    @Test
    fun classifyCommand_blocksDangerousAndFlagsSensitive() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "nayak_term_test").apply { mkdirs() }
        val engine = TerminalEngine(tempDir)
        val agent = AiTerminalAgent(engine)

        assertEquals(CommandRiskLevel.SAFE, engine.classifyCommand("ls -la"))
        assertEquals(CommandRiskLevel.SENSITIVE, engine.classifyCommand("rm -rf old_folder"))
        assertEquals(CommandRiskLevel.SENSITIVE, engine.classifyCommand("pip install requests"))
        assertEquals(CommandRiskLevel.BLOCKED, engine.classifyCommand("sudo rm -rf /"))

        val proposed = agent.proposeCommand("files dikhao")
        assertEquals("ls -la", proposed.command)
        assertTrue(proposed.explanation.isNotBlank())
    }
}
