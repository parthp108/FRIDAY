package com.health.friday.ai.tools

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.health.friday.ai.AiTool
import com.health.friday.ai.AiToolParameter
import com.health.friday.spotify.SpotifyAuth
import com.health.friday.spotify.SpotifyWebApiClient
import com.health.friday.voice.FridayTtsEngine

class SpotifyAiTool(
    private val context: Context,
    private val spotifyAuth: SpotifyAuth? = null,
    private val apiClient: SpotifyWebApiClient? = null,
    private val ttsEngine: FridayTtsEngine? = null
) : AiTool {

    override val name = "play_spotify_music"
    override val description = "Plays a specific song, artist, album, or playlist on Spotify, or controls playback (pause/next/previous)."

    override val parameters = listOf(
        AiToolParameter(
            name = "query",
            description = "The song, artist, album, or playlist to play on Spotify.",
            required = true
        ),
        AiToolParameter(
            name = "action",
            description = "Optional control action: 'play' (default), 'pause', 'next', or 'previous'.",
            required = false
        )
    )

    override suspend fun execute(arguments: Map<String, String>): String {
        val rawAction = arguments["action"]?.trim()?.lowercase().orEmpty()
        val query = arguments["query"]?.trim().orEmpty()

        val action = rawAction.ifBlank {
            when (query.lowercase()) {
                "pause", "stop" -> "pause"
                "next", "skip" -> "next"
                "previous", "prev", "back" -> "previous"
                else -> "play"
            }
        }

        if (action in setOf("pause", "next", "previous")) {
            val client = apiClient
            if (spotifyAuth?.isConnected() != true || client == null) {
                return "Connect your Spotify account in Settings to control playback directly."
            }
            val ok = when (action) {
                "pause" -> client.pausePlayback()
                "next" -> client.skipToNext()
                "previous" -> client.skipToPrevious()
                else -> false
            }
            return if (ok) {
                "Spotify playback: ${action}."
            } else {
                "Could not execute Spotify '$action'. Ensure Spotify is active on your device and your account is Premium."
            }
        }

        if (query.isBlank()) {
            return "What should I play on Spotify?"
        }

        // 1. Prefer direct Spotify Web API search & playback when authenticated
        val webClient = apiClient
        if (spotifyAuth?.isConnected() == true && webClient != null) {
            val match = runCatching { webClient.findBestMatch(query) }.getOrNull()
            if (match != null && runCatching { webClient.playUri(match.uri) }.getOrDefault(false)) {
                val label = if (match.artistName.isNotBlank()) {
                    "'${match.name}' by ${match.artistName}"
                } else {
                    "'${match.name}'"
                }
                runCatching { ttsEngine?.speak("Playing $label on Spotify.") }
                return "Playing $label on Spotify."
            }
        }

        // 2. Fallback to Spotify search deep link intent
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:$query"))
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            intent.setPackage("com.spotify.music")
            context.startActivity(intent)
            "Opened Spotify search for '$query'."
        } catch (e: Exception) {
            "Failed to launch Spotify. Ensure it is installed."
        }
    }
}
