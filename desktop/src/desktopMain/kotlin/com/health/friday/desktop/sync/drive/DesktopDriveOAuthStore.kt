package com.health.friday.desktop.sync.drive

import com.health.friday.desktop.sync.cloud.DpapiFileStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

internal data class DesktopDriveOAuthClientConfig(
    val clientId: String,
    val clientSecret: String
)

internal data class DesktopDriveOAuthCredentials(
    val clientId: String,
    val clientSecret: String,
    val refreshToken: String,
    val accountEmail: String? = null
)

/** Refresh tokens and the installed-app client secret are DPAPI protected. */
internal class DesktopDriveOAuthStore(
    private val secrets: DpapiFileStore = DpapiFileStore(
        DpapiFileStore.appDataFile("google-drive-oauth.dpapi")
    )
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun save(credentials: DesktopDriveOAuthCredentials) {
        require(credentials.clientId.isNotBlank())
        require(credentials.refreshToken.isNotBlank())
        writeJson(
            clientId = credentials.clientId,
            clientSecret = credentials.clientSecret,
            refreshToken = credentials.refreshToken,
            accountEmail = credentials.accountEmail.orEmpty()
        )
    }

    fun load(): DesktopDriveOAuthCredentials? {
        val plain = secrets.read() ?: return null
        try {
            val obj = json.parseToJsonElement(String(plain, Charsets.UTF_8)).jsonObject
            val clientId = obj["clientId"]?.jsonPrimitive?.content.orEmpty()
            val clientSecret = obj["clientSecret"]?.jsonPrimitive?.content.orEmpty()
            val refreshToken = obj["refreshToken"]?.jsonPrimitive?.content.orEmpty()
            val accountEmail = obj["accountEmail"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            if (clientId.isBlank() || refreshToken.isBlank()) return null
            return DesktopDriveOAuthCredentials(
                clientId = clientId,
                clientSecret = clientSecret,
                refreshToken = refreshToken,
                accountEmail = accountEmail
            )
        } finally {
            plain.fill(0)
        }
    }

    fun loadClientConfig(): DesktopDriveOAuthClientConfig? {
        val plain = secrets.read() ?: return null
        try {
            val obj = json.parseToJsonElement(String(plain, Charsets.UTF_8)).jsonObject
            val clientId = obj["clientId"]?.jsonPrimitive?.content.orEmpty()
            val clientSecret = obj["clientSecret"]?.jsonPrimitive?.content.orEmpty()
            if (clientId.isBlank()) return null
            return DesktopDriveOAuthClientConfig(
                clientId = clientId,
                clientSecret = clientSecret
            )
        } finally {
            plain.fill(0)
        }
    }

    /** Clears the user refresh token & email while retaining the installed-app OAuth client config. */
    fun clearAuthorization() {
        val existingClient = runCatching { loadClientConfig() }.getOrNull()
        if (existingClient == null) {
            secrets.delete()
            return
        }
        writeJson(
            clientId = existingClient.clientId,
            clientSecret = existingClient.clientSecret,
            refreshToken = "",
            accountEmail = ""
        )
    }

    fun clear() = secrets.delete()

    private fun writeJson(
        clientId: String,
        clientSecret: String,
        refreshToken: String,
        accountEmail: String
    ) {
        val plain = json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            buildJsonObject {
                put("clientId", clientId)
                put("clientSecret", clientSecret)
                put("refreshToken", refreshToken)
                if (accountEmail.isNotBlank()) put("accountEmail", accountEmail)
            }
        ).toByteArray(Charsets.UTF_8)
        try {
            secrets.write(plain)
        } finally {
            plain.fill(0)
        }
    }
}
