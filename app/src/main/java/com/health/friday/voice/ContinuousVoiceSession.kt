package com.health.friday.voice

import android.content.Context
import android.util.Log
import com.health.friday.voice.pipeline.LiveVoiceSessionEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ContinuousVoiceSession(
    private val context: Context,
    private val speechRecognizer: FridaySpeechRecognizer,
    private val liveVoiceSessionEngine: LiveVoiceSessionEngine? = null
) {
    enum class State {
        IDLE,
        STARTING,
        LISTENING,
        PROCESSING,
        FINISHED,
        ERROR
    }

    companion object {
        private const val TAG = "ContinuousVoiceSession"
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + Job())

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _remainingSeconds = MutableStateFlow(0)
    val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

    private var timerJob: Job? = null
    private var sessionStartTime = 0L

    @Volatile
    private var isRunning = false

    fun start(
        durationSeconds: Int = 45,
        onFinalText: suspend (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (isRunning) return

        isRunning = true
        sessionStartTime = System.currentTimeMillis()
        _state.value = State.STARTING
        _partialText.value = ""
        _remainingSeconds.value = durationSeconds

        timerJob = scope.launch {
            _state.value = State.LISTENING

            if (liveVoiceSessionEngine != null) {
                liveVoiceSessionEngine.startLiveSession(
                    sessionDurationMs = durationSeconds * 1000L,
                    onPartialText = { partial ->
                        if (isRunning) {
                            _partialText.value = partial
                        }
                    },
                    onUserSpeechCaptured = { text ->
                        if (isRunning && text.isNotBlank()) {
                            _partialText.value = text
                            _state.value = State.PROCESSING
                            try {
                                onFinalText(text)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error executing continuous speech handler", e)
                                onError(e.message ?: "Processing error")
                            } finally {
                                if (isRunning) {
                                    _state.value = State.LISTENING
                                    _partialText.value = ""
                                }
                            }
                        }
                    }
                )
            } else {
                speechRecognizer.startContinuousSession(
                    onSegmentRecognized = { text ->
                        if (isRunning && text.isNotBlank()) {
                            _partialText.value = text
                            _state.value = State.PROCESSING

                            scope.launch {
                                try {
                                    onFinalText(text)
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error executing continuous speech handler", e)
                                    onError(e.message ?: "Processing error")
                                } finally {
                                    if (isRunning) {
                                        _state.value = State.LISTENING
                                        _partialText.value = ""
                                    }
                                }
                            }
                        }
                    },
                    onPartialText = { text ->
                        if (isRunning) {
                            _partialText.value = text
                        }
                    },
                    onError = { err ->
                        Log.w(TAG, "Continuous session speech error: $err")
                    }
                )
            }

            while (isActive && isRunning) {
                val elapsed = (System.currentTimeMillis() - sessionStartTime) / 1000L
                val remaining = (durationSeconds - elapsed.toInt()).coerceAtLeast(0)
                _remainingSeconds.value = remaining

                if (remaining <= 0) {
                    Log.d(TAG, "Continuous session timer finished ($durationSeconds s)")
                    stop()
                    break
                }
                delay(250)
            }
        }
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false

        timerJob?.cancel()
        timerJob = null

        liveVoiceSessionEngine?.stopLiveSession()
        speechRecognizer.stopContinuousSession()

        _remainingSeconds.value = 0
        _state.value = State.FINISHED
    }

    fun destroy() {
        stop()
        scope.cancel()
    }
}
