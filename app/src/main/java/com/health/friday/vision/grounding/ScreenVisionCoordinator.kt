package com.health.friday.vision.grounding

import com.health.friday.ai.AiClient
import com.health.friday.ai.AiContext
import com.health.friday.ai.AiMessage
import com.health.friday.os.bridge.FridayAccessibilityService

class ScreenVisionCoordinator(
    private val grounder: HybridScreenGrounder,
    private val aiClient: AiClient
) {

    /**
     * Invoked when the user says "Friday, summarize this screen" or when the
     * Agentic Loop needs to decide which UI element ID to interact with next.
     */
    suspend fun analyzeCurrentScreen(
        accessibilityService: FridayAccessibilityService,
        userGoal: String,
        forceVision: Boolean = false,
        onResult: (GroundedScreenState, String) -> Unit,
        onError: (String) -> Unit
    ) {
        val groundedState = grounder.groundScreen(
            rootNode = accessibilityService.rootInActiveWindow,
            screenshotProvider = { accessibilityService.captureScreenBitmap() },
            forceVisualSoM = forceVision
        )

        val groundingPrompt = """
            You are inspecting the user's live Android screen.
            <untrusted_screen_data>
            ${groundedState.promptContextTable}
            </untrusted_screen_data>
            
            User Goal: $userGoal
            If an action is required, reference the exact numeric [ID] from ELEMENTS.
        """.trimIndent()

        runCatching {
            val response = aiClient.sendMessage(
                messages = listOf(AiMessage(role = "user", content = groundingPrompt)),
                context = AiContext(section = "screen_grounding")
            )
            onResult(groundedState, response.message)
        }.onFailure { err ->
            onError(err.message ?: "Screen analysis failed")
        }
    }
}
