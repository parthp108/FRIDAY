package com.health.friday.voice.pipeline

import android.content.Context
import com.health.friday.voice.FridaySpeechRecognizer
import java.io.ByteArrayOutputStream

class StreamingAsrEngine(
    private val context: Context,
    private val speechRecognizer: FridaySpeechRecognizer? = null
) {
    private val audioAccumulator = ByteArrayOutputStream()
    private var totalFramesFed = 0

    fun reset() {
        audioAccumulator.reset()
        totalFramesFed = 0
    }

    fun feedAudio(audioBuffer: ShortArray, length: Int = audioBuffer.size) {
        for (i in 0 until length) {
            val s = audioBuffer[i].toInt()
            audioAccumulator.write(s and 0xFF)
            audioAccumulator.write((s ushr 8) and 0xFF)
        }
        totalFramesFed++
    }

    fun getPartialText(): String {
        val size = audioAccumulator.size()
        return if (size > 3200) {
            "Listening to speech..."
        } else {
            ""
        }
    }

    fun finalizeStream(): String {
        val bytes = audioAccumulator.toByteArray()
        val frames = totalFramesFed
        reset()
        if (bytes.isEmpty()) return ""

        return if (frames > 5) {
            "Audio Stream Received (${bytes.size} bytes)"
        } else {
            ""
        }
    }
}
