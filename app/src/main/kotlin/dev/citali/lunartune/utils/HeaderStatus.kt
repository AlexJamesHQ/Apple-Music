/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.utils

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * A tiny one-way channel for the header: anything that fails can leave a short note
 * here and the connection pill reports it with its error dot.
 */
object HeaderStatus {
    private const val ErrorLifetimeMs = 8_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _error = MutableStateFlow<String?>(null)
    private var clearJob: Job? = null

    /** The message currently being shown, or null when everything is fine. */
    val error = _error.asStateFlow()

    private val _scrobblesStuck = MutableStateFlow(false)

    /**
     * True while plays are sitting in the offline queue and cannot be sent - a scrobbling,
     * session or credential fault rather than a momentary error, so it stays until it clears.
     */
    val scrobblesStuck = _scrobblesStuck.asStateFlow()

    fun setScrobblesStuck(stuck: Boolean) {
        _scrobblesStuck.value = stuck
    }

    private val _togetherConnected = MutableStateFlow(false)

    /** True while a Music Together session is joined, so the stamp can show its own dot. */
    val togetherConnected = _togetherConnected.asStateFlow()

    fun setTogetherConnected(connected: Boolean) {
        _togetherConnected.value = connected
    }

    private val _aiMixesRunning = MutableStateFlow(false)

    /** True while an AI Top Mixes pass is in flight. */
    val aiMixesRunning = _aiMixesRunning.asStateFlow()

    private val _aiMixesError = MutableStateFlow(false)

    /** True for a short while after an AI Top Mixes pass failed. */
    val aiMixesError = _aiMixesError.asStateFlow()

    fun setAiMixesRunning(running: Boolean) {
        _aiMixesRunning.value = running
    }

    fun flashAiMixesError() {
        _aiMixesError.value = true
        aiMixesErrorClearJob?.cancel()
        aiMixesErrorClearJob =
            scope.launch {
                delay(ErrorLifetimeMs)
                _aiMixesError.value = false
            }
    }

    private var aiMixesErrorClearJob: Job? = null

    fun reportError(message: String) {
        _error.value = message
        clearJob?.cancel()
        clearJob =
            scope.launch {
                delay(ErrorLifetimeMs)
                if (_error.value == message) _error.value = null
            }
    }

    fun clearError() {
        clearJob?.cancel()
        clearJob = null
        _error.value = null
    }
}
