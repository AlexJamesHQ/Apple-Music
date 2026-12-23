/*
 * Apple-Music (2026)
 * © Rukamori — github.com/rukamori (ported from ArchiveTune)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.playback

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

class SleepTimer(
    // The service rebuilds its CoroutineScope whenever it comes back from the dead
    // (`ensureScopesActive`). Holding the old one meant the countdown below was launched
    // into a cancelled scope and silently never ran - the timer appeared to do nothing.
    // So the scope is looked up at start time instead of captured once.
    private val scopeProvider: () -> CoroutineScope,
    player: Player,
    private val service: MusicService,
) : Player.Listener {
    /**
     * The player the countdown listens to. A crossfade can promote a different player mid-song,
     * and the timer has to follow it or the "stop after this song" branch never fires again.
     */
    var player: Player = player
        private set

    fun rebind(newPlayer: Player) {
        player = newPlayer
    }

    private val scope: CoroutineScope
        get() = scopeProvider()

    private var sleepTimerJob: Job? = null
    var triggerTime by mutableStateOf(-1L)
        private set
    var pauseWhenSongEnd by mutableStateOf(false)
        private set
    val isActive: Boolean
        get() = triggerTime != -1L || pauseWhenSongEnd

    /** Whole minutes left, 0 when the timer ends with the current song. */
    val remainingMinutes: Int
        get() {
            val left = triggerTime - System.currentTimeMillis()
            return if (left <= 0L) 0 else ((left + 59_999L) / 60_000L).toInt()
        }

    fun start(
        minutes: Int,
        finishCurrentSong: Boolean,
        fadeOut: Boolean,
    ) {
        clear()
        val durationMs = minutes.coerceAtLeast(1).minutes.inWholeMilliseconds
        val target = System.currentTimeMillis() + durationMs
        triggerTime = target
        sleepTimerJob =
            scope.launch {
                if (finishCurrentSong) {
                    delay(durationMs)
                    triggerTime = -1L
                    pauseWhenSongEnd = true
                    if (fadeOut) fadeBeforeSongEnd()
                } else {
                    if (fadeOut) fadeUntil(target) else delay(durationMs)
                    service.pauseFromSleepTimer()
                }
            }
    }


    /**
     * Legacy entry point kept for the older player and queue dialogs:
     * -1 means "pause when the song ends", anything else is a plain minute count.
     */
    fun start(minute: Int) {
        if (minute == -1) {
            clear()
            pauseWhenSongEnd = true
        } else {
            start(minutes = minute.coerceAtLeast(1), finishCurrentSong = false, fadeOut = false)
        }
    }

    fun clear() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        pauseWhenSongEnd = false
        triggerTime = -1L
        service.setSleepTimerVolumeFactor(1f)
    }

    private suspend fun fadeUntil(target: Long) {
        val fadeStart = target - FadeOutDurationMs
        val wait = fadeStart - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        while (true) {
            val remaining = target - System.currentTimeMillis()
            if (remaining <= 0L) break
            service.setSleepTimerVolumeFactor(remaining.toFloat() / FadeOutDurationMs)
            delay(FadeOutFrameMs)
        }
        service.setSleepTimerVolumeFactor(0f)
    }

    private suspend fun fadeBeforeSongEnd() {
        while (pauseWhenSongEnd) {
            val duration = player.duration
            if (duration == C.TIME_UNSET || duration <= 0L) {
                service.setSleepTimerVolumeFactor(1f)
                delay(FadeOutIdleCheckMs)
                continue
            }
            val remaining = (duration - player.currentPosition).coerceAtLeast(0L)
            service.setSleepTimerVolumeFactor((remaining.toFloat() / FadeOutDurationMs).coerceIn(0f, 1f))
            val speed = player.playbackParameters.speed.takeIf { it > 0f } ?: 1f
            val untilFade = ((remaining - FadeOutDurationMs) / speed).toLong()
            delay(if (untilFade > 0L) untilFade.coerceAtMost(FadeOutIdleCheckMs) else FadeOutFrameMs)
        }
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        if (pauseWhenSongEnd) {
            service.pauseFromSleepTimer()
        }
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        if (playbackState == Player.STATE_ENDED && pauseWhenSongEnd) {
            service.pauseFromSleepTimer()
        }
    }

    companion object {
        const val FadeOutDurationMs = 10_000L
        private const val FadeOutFrameMs = 50L
        private const val FadeOutIdleCheckMs = 500L
    }
}
