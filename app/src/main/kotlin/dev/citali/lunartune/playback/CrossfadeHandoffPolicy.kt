/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.playback

import dev.citali.lunartune.constants.CrossfadeCurve

internal data class PlayerGainSplit(
    val playerVolume: Float,
    val postVolumeGain: Float,
)

internal data class CrossfadeGainPair(
    val outgoingGain: Float,
    val incomingGain: Float,
)

/**
 * The two gains of a crossfade, written the way Vivi Music writes them.
 *
 * One progress value drives both sides: the outgoing song runs the chosen curve's fade-out and
 * the incoming song runs the same curve's fade-in over the same window, and nothing else is
 * applied on top. Earlier versions multiplied in a loudness-correction term and a peak ceiling,
 * which bent the curve the user had picked and made the middle of every fade dip or step; the
 * plain pair is what a crossfade is supposed to be.
 *
 * Both endpoints are exact - `(1, 0)` before the window and `(0, 1)` after it - so a fade that
 * is cut short still leaves the right song audible.
 */
internal fun calculateCrossfadeGains(
    curve: CrossfadeCurve,
    progress: Float,
): CrossfadeGainPair {
    val clampedProgress = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    return CrossfadeGainPair(
        outgoingGain = curve.fadeOut(clampedProgress).coerceIn(0f, 1f),
        incomingGain = curve.fadeIn(clampedProgress).coerceIn(0f, 1f),
    )
}

/** True once a seeked player has actually started moving, used to confirm a hand-over. */
internal fun hasPlaybackPositionAdvanced(
    previousPositionMs: Long,
    currentPositionMs: Long,
): Boolean = currentPositionMs > previousPositionMs

/**
 * Splits a wanted linear gain into the part the player can carry by itself and the part the
 * audio processor has to add on top: anything above unity is a boost, and a player volume above
 * one would clip before the processor ever saw it.
 */
internal fun splitPlayerAndPostGain(
    effectiveLinearGain: Float,
    maxSafeGainFactor: Float,
): PlayerGainSplit {
    val safeMax = maxSafeGainFactor.takeIf { it.isFinite() && it >= 1f } ?: 1f
    val clampedGain = effectiveLinearGain.takeIf { it.isFinite() }?.coerceIn(0f, safeMax) ?: 0f
    return if (clampedGain <= 1f) {
        PlayerGainSplit(playerVolume = clampedGain, postVolumeGain = 1f)
    } else {
        PlayerGainSplit(playerVolume = 1f, postVolumeGain = clampedGain)
    }
}
