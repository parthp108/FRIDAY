package com.health.friday.sovereign

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SovereignMeshStatus(
    val isScanning: Boolean = false,
    val discoveredNodes: List<DiscoveredMeshNode> = emptyList(),
    val trustedNodes: List<TrustedMeshNode> = emptyList(),
    val connectedHomeHubHost: String? = null,
    val isHomeHubAuthenticated: Boolean = false
)

class SovereignMeshCoordinator(context: Context) {

    val discoveryManager = LanMeshDiscoveryManager(context.applicationContext)
    val trustedNodeStore = TrustedMeshNodeStore(context.applicationContext)
    val homeWebSocketClient = SovereignHomeWebSocketClient()

    private val _connectedHomeHubHost = MutableStateFlow<String?>(null)
    val connectedHomeHubHost: StateFlow<String?> = _connectedHomeHubHost.asStateFlow()

    fun currentStatus(): SovereignMeshStatus = SovereignMeshStatus(
        isScanning = discoveryManager.isScanning.value,
        discoveredNodes = discoveryManager.discoveredNodes.value,
        trustedNodes = trustedNodeStore.all(),
        connectedHomeHubHost = _connectedHomeHubHost.value,
        isHomeHubAuthenticated = homeWebSocketClient.isConnectedAndAuthenticated()
    )

    fun startDiscovery() {
        discoveryManager.startMeshDiscovery()
        // Seed any previously trusted nodes into the discovery cache so tools see them immediately
        trustedNodeStore.all().forEach { trusted ->
            discoveryManager.registerStaticLanNode(
                nodeType = trusted.nodeType,
                serviceName = trusted.label.ifBlank { trusted.hostAddress },
                ipAddress = trusted.hostAddress,
                port = trusted.port
            )
        }
    }

    fun stopDiscovery() {
        discoveryManager.stopMeshDiscovery()
    }

    fun registerTrustedNode(
        nodeType: MeshNodeType,
        hostIp: String,
        port: Int,
        label: String,
        token: String? = null
    ): Boolean {
        val cleanIp = hostIp.trim()
        val node = TrustedMeshNode(
            nodeType = nodeType,
            hostAddress = cleanIp,
            port = port,
            label = label.trim().ifBlank { "$nodeType @ $cleanIp" },
            token = token?.trim()?.takeIf { it.isNotEmpty() }
        )
        val saved = trustedNodeStore.trust(node)
        if (saved) {
            discoveryManager.registerStaticLanNode(
                nodeType = node.nodeType,
                serviceName = node.label,
                ipAddress = node.hostAddress,
                port = node.port
            )
        }
        return saved
    }

    fun connectHomeHub(hostIp: String? = null, port: Int? = null, token: String? = null): Boolean {
        val trustedHome = trustedNodeStore.trustedNodes(MeshNodeType.HOME_ASSISTANT).firstOrNull()
        val discoveredHome = discoveryManager.discoveredNodes.value
            .firstOrNull { it.nodeType == MeshNodeType.HOME_ASSISTANT }

        val targetIp = hostIp?.trim()?.takeIf { it.isNotEmpty() }
            ?: trustedHome?.hostAddress
            ?: discoveredHome?.hostAddress
            ?: return false

        if (!MeshAddressPolicy.isPrivateLanIpv4(targetIp)) return false

        val targetPort = port ?: trustedHome?.port ?: discoveredHome?.port ?: 8123
        val targetToken = token?.trim()?.takeIf { it.isNotEmpty() } ?: trustedHome?.token.orEmpty()
        if (targetToken.isBlank()) return false

        homeWebSocketClient.connectLocalHub(targetIp, targetPort, targetToken)
        _connectedHomeHubHost.value = "$targetIp:$targetPort"
        return true
    }

    fun disconnectHomeHub() {
        homeWebSocketClient.disconnect()
        _connectedHomeHubHost.value = null
    }
}
