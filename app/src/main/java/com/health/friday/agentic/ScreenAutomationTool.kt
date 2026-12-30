package com.health.friday.agentic

import com.health.friday.agentic.react.PromptInjectionFirewall
import com.health.friday.agentic.react.SelfCorrectingReActOrchestrator
import com.health.friday.ai.AiClient
import com.health.friday.ai.AiTool
import com.health.friday.ai.AiToolOutcome
import com.health.friday.ai.AiToolParameter
import com.health.friday.bridge.NotificationIntelligenceStore
import com.health.friday.data.local.ActionLogDao
import com.health.friday.os.bridge.FridayAccessibilityService
import com.health.friday.os.core.FridayCoreService
import com.health.friday.vision.grounding.HybridScreenGrounder

class ScreenAutomationTool(
    private val aiClientProvider: () -> AiClient,
    private val actionLogDao: ActionLogDao,
    private val accessibilityProvider: () -> FridayAccessibilityService? = {
        FridayAccessibilityService.getInstance()
    }
) : AiTool {

    override val name = "automate_screen"

    override val description =
        "Inspects or automates the current Android screen using FRIDAY's Accessibility Service, " +
            "Ghost Finger gesture/node executor, and Human-in-the-Loop safety gate. " +
            "Actions: status, inspect, execute, back, home."

    override val parameters = listOf(
        AiToolParameter("action", "One of: status, inspect, execute, back, home.", required = true),
        AiToolParameter("goal", "Clear UI goal to complete on screen when action=execute."),
        AiToolParameter("max_steps", "Optional step limit between 1 and 10 (default 6).")
    )

    override suspend fun execute(arguments: Map<String, String>): String =
        executeTyped(arguments).message

    override suspend fun executeTyped(arguments: Map<String, String>): AiToolOutcome {
        val action = arguments["action"]?.trim()?.lowercase().orEmpty()
        val service = accessibilityProvider()

        if (action == "status") {
            val coreSnapshot = FridayCoreService.getLatestSnapshot()
            val notifConnected = NotificationIntelligenceStore.isListenerConnected.value
            val notifCount = NotificationIntelligenceStore.notifications.value.size
            val statusText = buildString {
                appendLine("FRIDAY OS Bridge Status:")
                appendLine("- Accessibility / Ghost Finger: ${if (service != null) "CONNECTED" else "DISABLED (enable in Android Accessibility Settings)"}")
                appendLine("- Core Orchestrator Service: ${if (coreSnapshot.updatedAtMs > 0L) "ACTIVE (last pkg: ${coreSnapshot.packageName})" else "IDLE"}")
                append("- Notification Intelligence: ${if (notifConnected) "CONNECTED" else "DISABLED"} ($notifCount captured)")
            }
            return AiToolOutcome.Success(
                statusText,
                mapOf(
                    "accessibilityConnected" to (service != null).toString(),
                    "notificationConnected" to notifConnected.toString()
                )
            )
        }

        if (service == null) {
            return AiToolOutcome.Failure(
                "FRIDAY Accessibility Service is not enabled. Enable it in Android Settings > Accessibility > FRIDAY, or open Settings > OS Bridges & Permissions."
            )
        }

        return when (action) {
            "back" -> {
                if (service.performBack()) AiToolOutcome.Success("Navigated back.")
                else AiToolOutcome.Failure("Could not perform global BACK action.")
            }
            "home" -> {
                if (service.performHome()) AiToolOutcome.Success("Navigated to Home screen.")
                else AiToolOutcome.Failure("Could not perform global HOME action.")
            }
            "inspect" -> {
                val rawDom = service.captureDistilledDom()
                if (rawDom.isBlank()) {
                    AiToolOutcome.Failure("No active window UI elements available to inspect right now.")
                } else {
                    val (sanitized, hadInjection) = PromptInjectionFirewall.sanitizeScreenContext(rawDom)
                    val prefix = if (hadInjection) "[Prompt-injection text filtered]\n" else ""
                    AiToolOutcome.Success(prefix + sanitized.take(3500))
                }
            }
            "execute" -> {
                val goal = arguments["goal"]?.trim().orEmpty()
                if (goal.isBlank()) {
                    return AiToolOutcome.Failure("Please provide a clear 'goal' for screen automation.")
                }
                val maxSteps = arguments["max_steps"]?.toIntOrNull()?.coerceIn(1, 10) ?: 6
                val orchestrator = SelfCorrectingReActOrchestrator(
                    accessibilityService = service,
                    screenGrounder = HybridScreenGrounder(),
                    aiClient = aiClientProvider(),
                    actionLogDao = actionLogDao
                )
                val result = orchestrator.executeReActGoal(
                    trustedUserGoal = goal,
                    requireHitlOnTier2 = true,
                    maxSteps = maxSteps
                )
                AiToolOutcome.Success(result)
            }
            else -> AiToolOutcome.Failure("Invalid automate_screen action '$action'. Use status, inspect, execute, back, or home.")
        }
    }
}
