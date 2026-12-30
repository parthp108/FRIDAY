package com.health.friday.ai.tools

import android.content.Context
import android.content.ContextWrapper
import com.health.friday.spotify.SpotifyAuth
import com.health.friday.spotify.SpotifyWebApiClient
import com.health.friday.voice.FridayTtsEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyAiToolTest {

    private val fakeContext: Context = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String?, mode: Int) = null
    }
    private val fakeAuth = SpotifyAuth(fakeContext)
    private val fakeApiClient = SpotifyWebApiClient(fakeContext, fakeAuth)
    private val fakeTtsEngine = FridayTtsEngine(fakeContext)
    private val tool = SpotifyAiTool(fakeContext, fakeAuth, fakeApiClient, fakeTtsEngine)

    @Test
    fun declaresRequiredQueryParameter() {
        assertTrue(tool.parameters.any { it.name == "query" && it.required })
    }

    @Test
    fun keepsToolName() {
        assertEquals("play_spotify_music", tool.name)
    }

    @Test
    fun blankQuery_asksWhatToPlay() = runBlocking {
        val result = tool.execute(mapOf("query" to "   "))
        assertTrue(result.contains("What should I play"))
    }

    @Test
    fun missingQuery_asksWhatToPlay() = runBlocking {
        val result = tool.execute(emptyMap())
        assertTrue(result.contains("What should I play"))
    }

    @Test
    fun playbackControlsRequireSpotifyConnection() = runBlocking {
        val toolNoAuth = SpotifyAiTool(fakeContext, spotifyAuth = null, apiClient = fakeApiClient, ttsEngine = fakeTtsEngine)
        val pauseResult = toolNoAuth.execute(mapOf("query" to "pause", "action" to "pause"))
        assertTrue(pauseResult.contains("Connect your Spotify account"))

        val nextResult = toolNoAuth.execute(mapOf("query" to "next"))
        assertTrue(nextResult.contains("Connect your Spotify account"))
    }
}
