package com.health.friday.sovereign

import com.health.friday.ai.AiTool
import com.health.friday.ai.AiToolOutcome
import com.health.friday.ai.AiToolParameter

class SovereignMeshTool(
    private val coordinator: SovereignMeshCoordinator
) : AiTool {

    override val name = "sovereign_mesh"

    override val description =
        "Manages FRIDAY's private Sovereign LAN Mesh (mDNS discovery of Home Assistant, Matter, " +
            "Wyoming speakers, or local LAN Ollama/LLM servers, plus deterministic smart-home calls). " +
            "Actions: status, start_scan, stop_scan, trust_node, connect_home, call_home_service, migraine_relief."

    override val parameters = listOf(
        AiToolParameter("action", "One of: status, start_scan, stop_scan, trust_node, connect_home, call_home_service, migraine_relief.", required = true),
        AiToolParameter("node_type", "For trust_node: HOME_ASSISTANT, MATTER_FABRIC, WYOMING_SPEAKER, LOCAL_LLM_SERVER, DESKTOP_HELPER."),
        AiToolParameter("host_ip", "Private LAN IPv4 address (e.g. 192.168.1.50)."),
        AiToolParameter("port", "TCP port (e.g. 8123 for Home Assistant, 11434 for Ollama)."),
        AiToolParameter("label", "Friendly name for the LAN node."),
        AiToolParameter("token", "Optional long-lived Home Assistant access token."),
        AiToolParameter("domain", "Home Assistant domain (e.g. light, switch, climate)."),
        AiToolParameter("service", "Home Assistant service (e.g. turn_on, turn_off)."),
        AiToolParameter("entity_id", "Home Assistant entity_id (e.g. light.bedroom).")
    )

    override suspend fun execute(arguments: Map<String, String>): String =
        executeTyped(arguments).message

    override suspend fun executeTyped(arguments: Map<String, String>): AiToolOutcome {
        val action = arguments["action"]?.trim()?.lowercase().orEmpty()

        return when (action) {
            "status" -> {
                val st = coordinator.currentStatus()
                val text = buildString {
                    appendLine("Sovereign LAN Mesh Status:")
                    appendLine("- mDNS Scan: ${if (st.isScanning) "ACTIVE" else "STOPPED"}")
                    appendLine("- Discovered LAN Nodes: ${st.discoveredNodes.size}")
                    st.discoveredNodes.forEach { n ->
                        appendLine("  • ${n.nodeType.name}: ${n.serviceName} (${n.hostAddress}:${n.port})")
                    }
                    appendLine("- Trusted LAN Nodes: ${st.trustedNodes.size}")
                    st.trustedNodes.forEach { n ->
                        appendLine("  • ${n.nodeType.name}: ${n.label} (${n.hostAddress}:${n.port})")
                    }
                    append("- Home Hub WebSocket: ${if (st.isHomeHubAuthenticated) "AUTHENTICATED (${st.connectedHomeHubHost})" else st.connectedHomeHubHost?.let { "CONNECTING ($it)" } ?: "DISCONNECTED"}")
                }
                AiToolOutcome.Success(text)
            }
            "start_scan" -> {
                coordinator.startDiscovery()
                AiToolOutcome.Success("Started Sovereign LAN mDNS mesh scan.")
            }
            "stop_scan" -> {
                coordinator.stopDiscovery()
                AiToolOutcome.Success("Stopped Sovereign LAN mDNS mesh scan.")
            }
            "trust_node" -> {
                val ip = arguments["host_ip"]?.trim().orEmpty()
                val port = arguments["port"]?.toIntOrNull() ?: 8123
                val typeRaw = arguments["node_type"]?.trim()?.uppercase() ?: "LOCAL_LLM_SERVER"
                val nodeType = runCatching { MeshNodeType.valueOf(typeRaw) }.getOrNull()
                    ?: return AiToolOutcome.Failure("Invalid node_type '$typeRaw'.")
                val label = arguments["label"]?.trim().orEmpty()
                val token = arguments["token"]

                val ok = coordinator.registerTrustedNode(nodeType, ip, port, label, token)
                if (ok) {
                    AiToolOutcome.Success("Trusted private LAN node ${nodeType.name} at $ip:$port.")
                } else {
                    AiToolOutcome.Failure("Rejected '$ip:$port'. Only private LAN IPv4 addresses (10.x, 172.16-31.x, 192.168.x, 127.0.0.1) and valid ports are allowed.")
                }
            }
            "connect_home" -> {
                val ok = coordinator.connectHomeHub(
                    hostIp = arguments["host_ip"],
                    port = arguments["port"]?.toIntOrNull(),
                    token = arguments["token"]
                )
                if (ok) {
                    AiToolOutcome.Success("Initiated Home Hub WebSocket connection to ${coordinator.connectedHomeHubHost.value}.")
                } else {
                    AiToolOutcome.Failure("Missing private LAN Home Assistant IP or long-lived access token. Register a trusted HOME_ASSISTANT node first.")
                }
            }
            "call_home_service" -> {
                val domain = arguments["domain"]?.trim().orEmpty()
                val service = arguments["service"]?.trim().orEmpty()
                val entityId = arguments["entity_id"]?.trim().orEmpty()
                if (domain.isBlank() || service.isBlank() || entityId.isBlank()) {
                    return AiToolOutcome.Failure("domain, service, and entity_id are required.")
                }
                val sent = coordinator.homeWebSocketClient.callHomeService(domain, service, entityId)
                if (sent) {
                    AiToolOutcome.Success("Sent Home Hub command $domain.$service for $entityId.")
                } else {
                    AiToolOutcome.Failure("Home Hub WebSocket is not connected/authenticated.")
                }
            }
            "migraine_relief" -> {
                if (!coordinator.homeWebSocketClient.isConnectedAndAuthenticated()) {
                    return AiToolOutcome.Failure("Home Hub WebSocket is not connected/authenticated.")
                }
                coordinator.homeWebSocketClient.engageRoomMigraineReliefMode()
                AiToolOutcome.Success("Activated Sovereign Room Migraine/Stress Relief scene.")
            }
            else -> AiToolOutcome.Failure("Invalid sovereign_mesh action '$action'.")
        }
    }
}
