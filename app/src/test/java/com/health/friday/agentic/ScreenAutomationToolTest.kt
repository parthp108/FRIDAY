package com.health.friday.agentic

import com.health.friday.ai.AiClient
import com.health.friday.ai.AiContext
import com.health.friday.ai.AiMessage
import com.health.friday.ai.AiResponse
import com.health.friday.ai.AiToolOutcome
import com.health.friday.nutrition.FakeActionLogDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenAutomationToolTest {

    private class FakeAiClient : AiClient {
        override suspend fun sendMessage(
            messages: List<AiMessage>,
            context: AiContext,
            onPartialResponse: ((String) -> Unit)?
        ): AiResponse = AiResponse(message = "Done")
    }

    @Test
    fun statusWorksAndExecuteFailsCleanlyWhenAccessibilityDisabled() = runBlocking {
        val tool = ScreenAutomationTool(
            aiClientProvider = { FakeAiClient() },
            actionLogDao = FakeActionLogDao(),
            accessibilityProvider = { null }
        )

        val status = tool.executeTyped(mapOf("action" to "status"))
        assertTrue(status is AiToolOutcome.Success)
        assertTrue(status.message.contains("Accessibility / Ghost Finger: DISABLED"))

        val exec = tool.executeTyped(mapOf("action" to "execute", "goal" to "Open Settings"))
        assertTrue(exec is AiToolOutcome.Failure)
        assertTrue(exec.message.contains("Accessibility Service is not enabled"))
    }
}
