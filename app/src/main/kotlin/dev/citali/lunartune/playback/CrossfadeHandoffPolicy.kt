/*
 * Apple-Music (2026)
 * © cognitiveshadows03 — github.com/cognitiveshadows03
 * © 2026 ΛLΞX JΛMΞS — github.com/AlexJamesHQ (fork modifications, GPL-3.0)
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package dev.citali.lunartune.playback

import dev.citali.lunartune.constants.CrossfadeCurve
import kotlin.math.abs


internal data class CrossfadeGainPair(
    val outgoingGain: Float,
    val incomingGain: Float,
)

internal data class PlayerGainSplit(
    val playerVolume: Float,
    val postVolumeGain: Float,
)

internal fun calculateCrossfadeMixGains(
    curve: CrossfadeCurve,
    progress: Float,
): CrossfadeGainPair {
    val clampedProgress = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    // Exactly what the curve says, the way Vivi Music fades: no loudness correction on top and no
    // peak ceiling. Both of those bent the curve the user picked - the middle of every fade went
    // quiet and then stepped back up, which is what made the fade sound worse than the switch.
    return CrossfadeGainPair(
        outgoingGain = curve.fadeOut(clampedProgress).coerceIn(0f, 1f),
        incomingGain = curve.fadeIn(clampedProgress).coerceIn(0f, 1f),
    )
}

/**
 * Equal-amplitude linear fade (`outgoing + incoming == 1.0`) for handing off between two
 * phase-aligned players rendering the exact same incoming track, avoiding the +3 dB spike that
 * equal-power curves produce on correlated signals.
 */
internal fun calculateCorrelatedHandoffGains(progress: Float): CrossfadeGainPair {
    val raw = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    // Ease the ends of the seam. The two gains still add up to exactly one, so nothing drops out
    // or doubles up in level, but neither side jumps away from or into full volume in a straight
    // line, which is what made the change of player feel like a switch being flicked.
    val t = raw * raw * (3f - 2f * raw)
    return CrossfadeGainPair(
        outgoingGain = 1f - t,
        incomingGain = t,
    )
}

/**
 * Splits a target linear gain (`0f..maxSafeGainFactor`) across `ExoPlayer.setVolume` (`0f..1f`)
 * and [PlaybackGainAndSyncAudioProcessor.postVolumeGain] (`1f..maxSafeGainFactor`) so positive
 * loudness normalization boosts above `1.0f` are preserved instead of clamped by ExoPlayer.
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

internal fun needsCorrectiveCrossfadeSeek(
    primaryPositionMs: Long,
    secondaryPositionMs: Long,
    maximumDriftMs: Long,
): Boolean {
    require(maximumDriftMs >= 0L)
    return abs(primaryPositionMs - secondaryPositionMs) > maximumDriftMs
}

internal fun hasPlaybackPositionAdvanced(
    positionAfterSeekMs: Long,
    currentPositionMs: Long,
): Boolean = currentPositionMs > positionAfterSeekMs

/**
 * Minimum buffered duration ahead of `localPlayer.currentPosition` required before scheduling
 * a muted PCM skip of [lagMs] milliseconds so dropping [lagMs] of frames cannot drain the
 * primary sample queue into a post-handoff rebuffer pause.
 */
internal fun requiredBufferBeforeCrossfadeSkipMs(
    lagMs: Long,
    postSkipCushionMs: Long,
    remainingTrackDurationMs: Long?,
    endGuardMs: Long,
): Long {
    val safeLag = lagMs.coerceAtLeast(0L)
    val safeCushion = postSkipCushionMs.coerceAtLeast(0L)
    val desired = safeLag + safeCushion
    if (remainingTrackDurationMs == null) return desired
    val availableBeforeEnd = (remainingTrackDurationMs - endGuardMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    return desired.coerceAtMost(availableBeforeEnd)
}
